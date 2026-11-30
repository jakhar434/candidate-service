# Design Document: Candidate Service

## 1. Overview

A REST API to create, view, update, delete, search and filter candidates, built with Java 21,
Spring Boot 4.1 and PostgreSQL. The codebase is deliberately small: 12 classes in three layers, each
with one clear job.

## 2. Architecture

```
HTTP request
  │
  ▼
CandidateController ── reads the request, validates it, chooses the status code
  │                     (GlobalExceptionHandler turns any exception into a JSON error)
  ▼
CandidateService ───── business rules and transactions
  │
  ▼
CandidateRepository ── database access (Spring Data JPA), including the search query
  │
  ▼
PostgreSQL ─────────── tables created by a Flyway migration
```

| Class | Responsibility |
|---|---|
| `CandidateController` | Maps URLs to service calls. Contains no business rules |
| `CandidateService` | Unique email, "not found", lowercasing input, page size limit |
| `CandidateRepository` | Spring Data interface: save, find, delete, and one search query |
| `Candidate`, `CandidateStatus` | Database entity and its status values |
| `CandidateRequest` | Incoming JSON, with validation rules as annotations |
| `CandidateResponse`, `PageResponse` | Outgoing JSON |
| `GlobalExceptionHandler` | Converts exceptions to error responses in one place |
| `CandidateNotFoundException`, `DuplicateEmailException` | The two business errors |

- The API uses separate request and response records and never exposes the entity, so the tables can
  change without changing the API, and clients cannot set fields such as `id`.
- All database work happens inside the service's transaction (`spring.jpa.open-in-view=false`).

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

- **Skills are a separate table**, one row per skill, so `java` never matches `javascript` and the
  skill filter can use an index.
- **Email is unique in the database** and stored in lowercase, so the same address in a different
  letter case is a duplicate.
- **Indexes** exist for each filter: `status`, `lower(location)`, `years_of_experience`, `skill`.
- **Flyway** owns the schema. Hibernate only validates it (`ddl-auto=validate`), so the application
  does not start if the entity and the tables disagree.

## 4. API

Base path `/api/v1/candidates`. The endpoint list and examples are in the [README](../README.md).

- `POST` returns `201` with a `Location` header; `GET` and `PUT` return `200`; `DELETE` returns `204`.
- `PUT` replaces the whole candidate and uses the same body and validation as `POST`.
- Search returns one page at a time (`page`, `size`), newest first. The page size is limited to 100.

## 5. Search and filtering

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

- When a parameter is null, its line is true for every row, so that filter is skipped. The filters
  that are supplied are combined with AND.
- Every value is a bind parameter, so SQL injection is not possible.
- The skill filter becomes an `EXISTS` sub-query, so a candidate never appears twice.
- Skills for a whole page are loaded in one extra query (`@BatchSize`), not one query per candidate.
- The service lowercases `q`, `location` and `skill`, which makes the search case-insensitive.

## 6. Validation and error handling

Input is checked by annotations on `CandidateRequest` and again by database constraints.
Every error is returned in the same JSON format (Spring's `ProblemDetail`).

| Situation | Response |
|---|---|
| Invalid field in the body | `400`, listing each field and its message |
| Malformed JSON, unknown status, wrong type in the URL or a filter | `400` |
| Unknown id | `404` |
| Email already used, including two simultaneous requests caught by the database constraint | `409` |
| Unexpected error | `500` with a generic message; details go to the log only |

## 7. Design decisions

| Decision | Reason | Alternative |
|---|---|---|
| PostgreSQL | Real constraints and indexes; same database engine in tests and at runtime | H2 (simpler setup, different SQL behaviour) |
| Flyway migrations | Schema changes are versioned in Git | Hibernate auto-DDL (not safe for real data) |
| One JPQL query for search | Reads like plain SQL | JPA Specifications, which build the query from only the filters in use |
| Request and response records | API is independent of the tables | Returning the entity directly |
| Offset paging (`page`, `size`) | Simple for clients | Cursor paging for very deep pages |
| Embedded PostgreSQL in tests | Tests need no Docker and no installed database | Testcontainers |
| Spring Boot 4.1.3 | Latest patch release of a supported line | 4.2.0, released only days earlier |

## 8. Scaling to many more users and records

The application holds no state between requests, so **more users** are handled by running more
instances behind a load balancer. **More records** put the pressure on the database and the search.
Changes would be made in this order, after measuring slow queries and response times:

1. **Text search:** add a trigram index (`pg_trgm`), because `LIKE '%text%'` cannot use a normal index.
2. **Search query:** build the SQL from only the filters in use, so the database can choose the best
   index for each search.
3. **Paging:** move to cursor paging, because offset paging and exact totals slow down on deep pages.
4. **Connections:** tune the connection pool and add a pooler (PgBouncer) as instances increase.
5. **Read load:** send searches to read replicas and cache frequently read candidates (Redis).
6. **Advanced search:** use a search engine (OpenSearch/Elasticsearch) for ranking and typo
   tolerance, kept in sync from PostgreSQL, which remains the source of truth.
7. **Very large data:** partition or shard the tables, and move slow jobs such as bulk imports to a queue.

## 9. Known limitations

| Limitation | Effect | Next step |
|---|---|---|
| No authentication | Anyone who can reach the API can use it | Spring Security with OAuth2/JWT and roles |
| No protection against concurrent edits | The last save wins | A version column checked on update, returning `409` |
| Fixed sort order | Always newest first | A `sort` parameter limited to a fixed list of fields |
| One skill per search | Cannot ask for several skills at once | Accept a list of skills |
| `%` and `_` in search text act as wildcards | Broader matches than typed; still safe, as values are bind parameters | Escape them before the `LIKE` |

## 10. Testing

34 automated tests, run with `./mvnw verify`. No Docker or installed database is needed.

| Level | Class | What it covers |
|---|---|---|
| Unit | `CandidateServiceTest` | Business rules, with a mocked repository |
| Web | `CandidateControllerTest` | Status codes, validation and error JSON, with a mocked service |
| Database | `CandidateRepositoryTest` | The search query and constraints on a real PostgreSQL |
| End to end | `CandidateApiIntegrationTest` | Create → read → search → update → delete on the whole application |
