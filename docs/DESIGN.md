# Design Document: Candidate Service

## 1. Goal and approach

Build a small service for managing candidates that meets every requirement and is **simple enough to
explain line by line**. Where there was a choice, I picked the most common, well-understood option.
Things I left out on purpose are listed in section 9, with the point at which I would add them.

## 2. Architecture

One Spring Boot application with three layers. Each layer only talks to the one below it.

```
HTTP request
  │
  ▼
CandidateController ── HTTP only: read the request, validate it (@Valid), choose the status code
  │                     GlobalExceptionHandler turns any exception into a JSON error
  ▼
CandidateService ───── business rules and transactions
  │
  ▼
CandidateRepository ── database access (Spring Data JPA), including the search query
  │
  ▼
PostgreSQL ─────────── tables created by a Flyway migration
```

| Class | Its one job |
|---|---|
| `CandidateController` | Maps URLs to service calls. No business rules |
| `CandidateService` | Unique email, "not found", lowercasing input, page size cap |
| `CandidateRepository` | An interface. Spring Data generates save/find/delete; the search is one written query |
| `Candidate`, `CandidateStatus` | The database entity and its status values |
| `CandidateRequest` | JSON coming in, with the validation rules as annotations |
| `CandidateResponse`, `PageResponse` | JSON going out |
| `GlobalExceptionHandler` | One place that turns exceptions into error responses |
| `CandidateNotFoundException`, `DuplicateEmailException` | The two business errors |

**Two rules that keep it clean**
- The API never returns the entity itself. It uses separate request and response records, so the
  database tables can change without changing the API, and clients cannot set fields like `id`.
- `spring.jpa.open-in-view=false`: all database work happens inside the service's transaction, not
  later while the JSON is being written.

## 3. Data model

```
candidates                                         candidate_skills
──────────────────────────────────────             ──────────────────────────────────
id                  BIGINT, generated, PK   ◄───── candidate_id  FK, ON DELETE CASCADE
first_name          VARCHAR(100) NOT NULL          skill         VARCHAR(50), lowercase
last_name           VARCHAR(100) NOT NULL          PK (candidate_id, skill)
email               VARCHAR(255) NOT NULL UNIQUE   (stored in lowercase)
phone, location     optional
years_of_experience INT
status              VARCHAR(20) NOT NULL
created_at, updated_at   TIMESTAMPTZ
```

- **Skills have their own table**, one row per skill. If skills were one text column, searching for
  `java` would also match `javascript`, and the search could not use an index.
- **Email is unique in the database**, not only checked in code. Emails are stored in lowercase, so
  `Asha@x.com` and `asha@x.com` count as the same.
- **Indexes match the filters**: `status`, `lower(location)`, `years_of_experience` and `skill`.
- **Flyway owns the schema.** The SQL file is versioned in Git. Hibernate runs with `ddl-auto=validate`,
  so the app refuses to start if the entity and the tables disagree.

## 4. API design

- One resource, with a versioned path: `/api/v1/candidates`.
- Status codes: `201` + `Location` header on create, `200` on read and update, `204` on delete,
  `400` invalid input, `404` unknown id, `409` duplicate email, `500` unexpected error.
- `PUT` replaces the whole candidate. It uses the same request body and the same validation as create.
- Search results come one page at a time (`page`, `size`), newest first. The page size is capped at 100,
  so one request can never load the whole table.

## 5. How search works

Search is one query in `CandidateRepository`. Every filter is optional:

```sql
SELECT c FROM Candidate c
WHERE (:q IS NULL OR lower(concat(c.firstName, ' ', c.lastName)) LIKE :q OR c.email LIKE :q)
  AND (:status IS NULL OR c.status = :status)
  AND (:location IS NULL OR lower(c.location) = :location)
  AND (:skill IS NULL OR :skill MEMBER OF c.skills)
  AND (:minExperience IS NULL OR c.yearsOfExperience >= :minExperience)
  AND (:maxExperience IS NULL OR c.yearsOfExperience <= :maxExperience)
```

- **How a filter is skipped:** when a parameter is null, `(:x IS NULL OR ...)` is true for every row,
  so that line filters nothing. The filters that are given are combined with AND.
- **No SQL injection:** every value is a bind parameter. User input is never glued into the SQL text.
- **The skill filter** becomes an `EXISTS` sub-query on `candidate_skills`, so it matches the whole
  skill name and a candidate never appears twice.
- **No N+1 queries:** for a page of candidates, Hibernate loads all their skills in one second query
  (`@BatchSize`), not one query per candidate. I confirmed both points by reading the SQL in the log.
- The service lowercases `q`, `location` and `skill` before calling the query, so search is
  case-insensitive.

**Trade-off.** I chose one fixed query because it reads like plain SQL. The cost is that the SQL always
contains all six conditions, and `LIKE '%text%'` cannot use a normal index. That is fine at this size.
Section 8 says what I would change with more data.

## 6. Validation and error handling

Input is checked in two places: annotations on `CandidateRequest` give the client a clear message, and
database constraints (`NOT NULL`, `UNIQUE`) protect the data even if a bug skips the first check.

| Situation | How it is handled | Response |
|---|---|---|
| A field is invalid | `@Valid` on the request body | 400, with each field and its message |
| Malformed JSON, or an unknown status value | Spring's built-in handling | 400 |
| Wrong type in the URL or a filter (for example `status=HIRING`) | Spring's built-in handling | 400 |
| Unknown id | `CandidateNotFoundException` | 404 |
| Email already used | Checked in the service → `DuplicateEmailException` | 409 |
| Two requests create the same email at the same moment | The database `UNIQUE` constraint rejects the second | 409 |
| Anything unexpected | Logged with the stack trace | 500 with a generic message, no internal details |

All errors use Spring's `ProblemDetail` JSON (`status`, `title`, `detail`, `instance`), so clients
handle one format.

## 7. Key decisions and trade-offs

| Decision | Why | When I would choose differently |
|---|---|---|
| Spring Boot 4.1.3, Java 21 | Latest patch of the supported line. I skipped 4.2.0 because it was 10 days old | Move to 4.2 after a few patch releases |
| PostgreSQL | A real constraint and index model, and the same engine in tests and when running | — |
| Flyway + `ddl-auto=validate` | Schema changes are versioned and reviewed like code | — |
| One JPQL query for search | Easy to read and explain | JPA Specifications, to build the query from only the filters in use, when there are many more filters or much more data |
| Records for request and response, mapping written by hand | Every conversion is visible; nothing is generated | A mapping library once there are many DTOs |
| `PUT` only, no `PATCH` | One request shape and one set of rules | `PATCH` if clients need to change single fields |
| Hard delete | Matches the requirement | Soft delete if history or recovery matters |
| Paging with `page` and `size` | Familiar to clients | Cursor paging for very deep pages |
| Embedded PostgreSQL in tests | Tests run on the real engine without Docker | Testcontainers where Docker is available |

## 8. Scaling to many more users and records

The application keeps no state in memory between requests, so **more users** is the easier half: run
more copies behind a load balancer. The harder half is **more records**, where the database and the
search become the limit. I would measure first (slow-query log, `EXPLAIN ANALYZE`, response times per
endpoint) and then change things in this order:

**Stage 1: one database, up to a few million candidates**
1. **Text search:** add a trigram index (`pg_trgm`) so `LIKE '%text%'` uses an index instead of reading
   every row.
2. **Search query:** build the SQL from only the filters in use (JPA Specifications), so the database
   can pick the best index for each search.
3. **Paging:** switch to cursor paging ("rows after id X"). Offset paging gets slower on deep pages,
   and the total count becomes expensive.
4. **Connections:** size the connection pool on purpose (default 10 per copy), and add PgBouncer when
   there are many copies of the app.

**Stage 2: heavy read traffic**
1. **Read replicas** for searches; writes stay on the primary database.
2. **A cache** (Redis) for frequently read candidates, cleared on update and delete.
3. **A search engine** (OpenSearch or Elasticsearch) for typo tolerance and ranking, kept in sync from
   the database, which stays the source of truth.

**Stage 3: very large**
1. Partition or shard the data, for example by customer if this became a multi-company product.
2. A queue for slow jobs such as bulk imports, so API calls stay fast.
3. Metrics, tracing and alerts.

## 9. Left out on purpose

| Not implemented | Effect today | What I would add |
|---|---|---|
| Authentication and roles | Anyone who can reach the API can use it | Spring Security with OAuth2/JWT, read-only and admin roles |
| Protection against two people editing the same candidate | The last save wins | A version column (`@Version`) sent back by the client (`If-Match`), returning 409 on conflict |
| Sort options | Always newest first | A `sort` parameter limited to a fixed list of fields |
| Several skills in one search | One `skill` per search | A list of skills, with the dynamic query from section 8 |
| Escaping `%` and `_` in search text | They act as wildcards. Safe, because they are still bind parameters | Escape them before the `LIKE` |
| `PATCH`, soft delete, audit history, Docker packaging | — | When a real need appears |

## 10. Testing

34 automated tests at four levels, run with `./mvnw verify`:

| Level | Class | Purpose |
|---|---|---|
| Unit | `CandidateServiceTest` | Business rules alone, with a mocked repository. Fast; no Spring |
| Web | `CandidateControllerTest` | Status codes, validation and error JSON, with a mocked service |
| Database | `CandidateRepositoryTest` | The search query and constraints on a real PostgreSQL |
| End to end | `CandidateApiIntegrationTest` | The whole app: create → read → search → update → delete |

The tests include the cases most likely to hide bugs: `java` must not match `javascript`, an email in a
different case is a duplicate, a search with no filters works, a duplicate caught only by the database
returns 409, and an unexpected error does not leak internal details.
