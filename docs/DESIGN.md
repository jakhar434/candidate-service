# Design Document: Candidate Service

## 1. Goal and approach

Build a small, production-minded service for managing candidates that is **simple enough to explain
line by line**. Where there was a choice, I picked the most common, well-understood option and wrote down
the alternative and when I would switch.

## 2. Architecture

A single Spring Boot application with three classic layers:

```
HTTP request
  │
  ▼
RequestIdFilter ──── assigns X-Request-Id, logging context, access-log line
  │
  ▼
Spring Security ──── HTTP Basic, role checks (VIEWER / ADMIN), deny by default
  │
  ▼
CandidateController ── HTTP only: parse, validate (@Valid), pick status codes
  │                      GlobalExceptionHandler turns exceptions into problem-details JSON
  ▼
CandidateService ──── business rules, transactions, DTO <-> entity mapping
  │
  ▼
CandidateRepository ─ Spring Data JPA + Specifications (dynamic filters)
  │
  ▼
PostgreSQL ────────── schema owned by Flyway migrations
```

**Rules that keep it maintainable**
- Controllers contain no business logic; services contain no HTTP concepts.
- Entities never leave the service layer. The API uses separate request and response records, so the
  database can change without breaking clients.
- `spring.jpa.open-in-view=false`: all database work happens inside service transactions, never while the
  response is being written.

## 3. Key decisions and trade-offs

| Decision | Why | Alternative, and when I would switch |
|---|---|---|
| **Spring Boot 4.1.3**, Java 21 | Latest patch of the supported line. Boot 3.5 had its last open-source release in June 2026. I skipped 4.2.0 because it was released 10 days before I started. | Boot 4.2 after a few patch releases |
| **PostgreSQL** | Real constraints, functional indexes, a mature planner, and the same engine in tests and production | — |
| **Flyway** migrations, Hibernate `ddl-auto=validate` | The schema is versioned and reviewed in Git, and the app refuses to start if the entity and schema disagree | Liquibase (equivalent) |
| **Spring Data JPA + Specifications** for search | One endpoint, any combination of optional filters, values always bind parameters | Querydsl or jOOQ for very complex queries; a search engine at scale (section 9) |
| **Records + hand-written mapper** | Every conversion is visible and debuggable; no code generation to explain | MapStruct once there are many DTOs |
| **PUT = full replacement**, no PATCH | Simple, predictable semantics: the same request shape and rules as create | PATCH (JSON Merge Patch) if clients need partial updates |
| **Hard delete** | Matches the requirement and keeps queries simple | Soft delete (`deleted_at`) plus an audit table if history or GDPR workflows matter |
| **Offset paging** (`page`, `size`) | Familiar to clients, and supports "jump to page N" | Keyset (cursor) paging for deep pages at scale |
| **HTTP Basic, in-memory users** | Shows authentication and role checks with no extra infrastructure | OAuth2/OIDC with JWTs from an identity provider (section 9) |
| **Embedded PostgreSQL in tests** (Zonky) | Tests run on the real engine without Docker; plain `./mvnw verify` works anywhere | Testcontainers when Docker is available in CI; H2 rejected because its SQL differs from PostgreSQL |
| `IDENTITY` primary keys | Simplest option and native to PostgreSQL | Sequences with pooled allocation for batch inserts; UUIDs if IDs must be generated outside the database |

## 4. Data model

```
candidates                                      candidate_skills
───────────────────────────────────────         ─────────────────────────────
id                  BIGINT identity  PK   ◄──── candidate_id  FK, ON DELETE CASCADE
first_name          VARCHAR(100) NOT NULL       skill         VARCHAR(50)  (lowercase)
last_name           VARCHAR(100) NOT NULL       PK (candidate_id, skill)
email               VARCHAR(255) NOT NULL UNIQUE   (stored lowercase)
phone, location, current_title   optional
years_of_experience INT  CHECK 0..50
status              VARCHAR(20) NOT NULL CHECK (NEW … REJECTED)
created_at, updated_at  TIMESTAMPTZ
version             BIGINT   (optimistic locking)
```

- **Skills in their own table**: in a single text column, `java` would also match `javascript`,
  and the column could not be indexed for exact lookups.
- **Validation happens twice**: Bean Validation gives clients friendly messages, and database constraints
  (`NOT NULL`, `UNIQUE`, `CHECK`) protect the data even from code paths that skip the API.
- **Normalization**: emails and skills are trimmed and lowercased with `Locale.ROOT`, so duplicates differing only in case
  are impossible. Blank optional text is stored as `NULL`.
- **Indexes** match the filters: `status`, `lower(location)`, `years_of_experience`, `skill`, and
  `(created_at, id)` for the default sort.

## 5. API design

- Resource-oriented, versioned base path: `/api/v1/candidates`.
- Status codes: `201` + `Location` on create, `204` on delete, `400` invalid input, `401`/`403` security,
  `404` unknown id, `409` duplicate email or concurrent update, `500` unexpected.
- **One error format**, RFC 9457 problem details, for every error including security errors, with a
  per-field `errors` list for validation. Enum errors list the allowed values. Stack traces, SQL and class
  names are never returned.
- **Paging guardrails**: page size capped at 100. Sorting is only allowed on a whitelist of fields, so
  clients cannot sort on unindexed columns or trigger errors. `id` is always added as a tie-breaker, so a
  row never appears on two pages.
- Paged results use a dedicated `PageResponse` record, because Spring's `Page` JSON is not a stable contract.

## 6. How search works

`CandidateSpecifications.matching(criteria)` adds one predicate per criterion that is present and joins
them with AND. This is the SQL Hibernate actually generated for
`?skills=java&location=bengaluru&minExperience=3&maxExperience=10&sort=yearsOfExperience,desc`,
taken from the application log:

```sql
select ... from candidates c1_0
where lower(c1_0.location)=?
  and exists(select 1 from candidate_skills s1_0 where c1_0.id=s1_0.candidate_id and s1_0.skill=?)
  and c1_0.years_of_experience>=? and c1_0.years_of_experience<=?
order by c1_0.years_of_experience desc, c1_0.id desc
offset ? rows fetch first ? rows only;

select s1_0.candidate_id, s1_0.skill from candidate_skills s1_0 where s1_0.candidate_id = any (?);
```

- **Every value is a bind parameter (`?`)**, so SQL injection is not possible.
- **The skill filter is an `EXISTS` sub-query** (JPA `MEMBER OF`), so a candidate appears once even when
  several skills match. No `DISTINCT` is needed.
- **No N+1 queries**: `@BatchSize` loads the skills for the whole page in **one** second query,
  instead of one query per candidate.
- **Free text** uses `LIKE '%term%'` with `%` and `_` escaped, so user input cannot act as a wildcard.
  This query cannot use a B-tree index; section 9 covers how it scales.

## 7. Error handling, concurrency and logging

| Situation | Handled by | Response |
|---|---|---|
| Field validation fails | Bean Validation → `MethodArgumentNotValidException` | 400 with a per-field list |
| Malformed JSON, or an unknown enum value | `HttpMessageNotReadableException` | 400 naming the field and its allowed values |
| Wrong type in the path or a query parameter | `TypeMismatchException` | 400 |
| Unknown id | `CandidateNotFoundException` | 404 |
| Email already used | Checked in the service → `DuplicateEmailException` | 409 |
| Two requests race to use the same email | Database `UNIQUE` → `DataIntegrityViolationException` | 409 (same message) |
| Two transactions update the same row at once | `@Version` → `OptimisticLockingFailureException` | 409 "reload and retry" |
| Anything else | Catch-all handler; full stack trace logged | 500 with a generic message and the request ID |

**Concurrency scope:** `@Version` prevents lost updates between overlapping transactions. To protect a
user who edits a record they loaded minutes ago, the client must send back the version it read,
normally as an `ETag` / `If-Match` header. That is a documented next step, not implemented.

**Logging:**
- Every request gets an `X-Request-Id`, either the caller's own (accepted only if it is short and
  alphanumeric, to prevent log injection) or a new UUID.
- The ID goes on every log line through the MDC and into the response header.
- One access-log line per request records method, path, status and duration. Only the path is logged,
  never the query string, because searches can contain names or emails.
- Services log IDs only, never personal data.

## 8. Security

- **Authentication**: HTTP Basic. Passwords are BCrypt-hashed in memory, and credentials come from
  environment variables. The app refuses to start with missing credentials; development values exist
  only in the `local` profile.
- **Authorization**: `VIEWER` can read and search, `ADMIN` can also write. Anything not explicitly
  allowed is denied.
- **CSRF disabled on purpose**: the API is stateless and uses the `Authorization` header, not cookies.
- **Input**: validated at the API and again by database constraints. Queries are parameterized, and LIKE
  wildcards are escaped.
- **Output**: no stack traces or internals in responses; no personal data in logs.

**Known limits:**
- Basic auth must run behind HTTPS.
- BCrypt runs on every request, which is deliberately CPU-expensive.
- Users are fixed in configuration.

All three are addressed by the token-based approach in section 9.

## 9. Scaling plan: many more users and records

The service is **stateless**, so the application tier scales horizontally from day one. Run more
instances behind a load balancer and use `/actuator/health` for health checks. The real limits are the
database, search, and authentication cost. Before changing anything, I would measure p95 latency per
endpoint, slow queries (`pg_stat_statements`, `EXPLAIN ANALYZE`) and connection-pool saturation.
I would then evolve in stages:

**Stage 1: up to roughly a few million candidates on one database**
1. **Text search**: add the `pg_trgm` extension with GIN trigram indexes on name, email and title, so
   `LIKE '%term%'` uses an index instead of a full table scan.
2. **Paging**: switch deep paging to keyset (cursor) paging, `WHERE (created_at, id) < (?, ?)`. Offset
   paging gets slower the deeper the page.
3. **Counting**: skip or cache exact `COUNT(*)` totals for broad searches.
4. **Connections**: size the connection pool deliberately (instances × pool size must stay below
   PostgreSQL's connection limit), and put PgBouncer in front when there are many instances.
5. **Authentication**: replace Basic auth with OAuth2/OIDC JWTs. Token checks are cheap signature
   verifications, users live in an identity provider, and per-user permissions become possible.

**Stage 2: heavy read traffic and richer search**
1. **Read replicas** for search and reads; writes stay on the primary.
2. **Caching**: Redis for hot `GET /{id}` lookups, invalidated on update and delete.
3. **Search engine**: move search to OpenSearch or Elasticsearch for relevance ranking, typo tolerance,
   facets ("how many candidates per skill") and fast aggregations. Keep it in sync with the transactional
   outbox pattern or CDC (Debezium), so the database stays the source of truth.
4. **Edits**: `ETag` / `If-Match` for safe concurrent edits by people.
5. **Traffic control**: rate limiting at an API gateway.

**Stage 3: very large or multi-company (recruiting CRM) scale**
1. **Multi-tenancy**: a `tenant_id` column on every table, leading every index, enforced with PostgreSQL
   row-level security. Partition or shard by tenant when one database is no longer enough.
2. **Async work**: a message queue for heavy jobs such as bulk imports, resume parsing and notifications,
   so API calls stay fast.
3. **Data lifecycle**: soft delete, an audit trail, archiving of old candidates, and retention or
   right-to-be-forgotten workflows for personal data.
4. **Observability**: Micrometer metrics, OpenTelemetry tracing and SLO-based alerts.
5. **Schema changes**: zero-downtime migrations using expand-then-contract.

## 10. Testing strategy

52 automated tests at four levels, run with `./mvnw verify`. JaCoCo reports 98% instruction coverage
and 83% branch coverage.

| Level | Tests | Purpose |
|---|---|---|
| Unit | `CandidateServiceTest` | Business rules in isolation; fast; no Spring |
| Web | `CandidateControllerTest` | HTTP contract: status codes, validation, error JSON, roles, request ID |
| Database | `CandidateRepositoryTest`, `CandidateSpecificationsTest` | Real PostgreSQL: schema/entity match, constraints, every filter |
| End to end | `CandidateApiIntegrationTest` | Whole app wired together with real security and database |

Tests also cover the cases most likely to hide bugs:
- `java` must not match `javascript`
- `%` and `_` in search text are literal
- an email in a different case counts as a duplicate
- a database-level duplicate caused by a race returns 409
- an unexpected exception never leaks internal details

## 11. Not implemented (deliberately)

The following are deliberately left out to keep the scope small:
- PATCH
- soft delete and audit history
- `ETag` / `If-Match` concurrency control
- OAuth2
- a search engine
- Docker packaging

Each one is listed above with the point at which I would add it.
