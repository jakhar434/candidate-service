# Candidate Service

A REST API to **create, view, update, delete, search and filter candidates**, built with
Java 21, Spring Boot 4.1 and PostgreSQL.

- Design and trade-offs: [docs/DESIGN.md](docs/DESIGN.md) (includes the scaling plan)
- How AI was used: [docs/AI_USAGE.md](docs/AI_USAGE.md)

## Features

| Requirement | How it is met |
|---|---|
| Create / view / update / delete | `POST`, `GET`, `PUT`, `DELETE` on `/api/v1/candidates` |
| Search | `q` parameter: case-insensitive text search on name, email and job title |
| Filter on multiple criteria | `status`, `location`, `skills` (all must match), `minExperience`, `maxExperience`, combined with AND |
| Invalid input and errors | Bean Validation plus one error format (RFC 9457 problem details) for every error |
| Persistence | PostgreSQL, schema managed by Flyway migrations |
| Automated tests | 52 tests: unit, web layer, database and end-to-end. No Docker needed |
| Security | HTTP Basic with two roles: `VIEWER` can read, `ADMIN` can also write |
| Logging | A request ID on every log line and response, one access-log line per request, no personal data in logs |
| API documentation | Swagger UI at `/swagger-ui.html` |

## Prerequisites

| Tool | Version | Notes |
|---|---|---|
| JDK | 21 | Maven itself is not needed: the project includes the Maven wrapper (`./mvnw`) |
| PostgreSQL | 16 (tested) | Only needed to **run** the app. Tests start their own embedded PostgreSQL |

### 1. Point `JAVA_HOME` at a JDK 21

Choose the JDK 21 installation explicitly. On macOS, list the installed JDKs and their paths:

```bash
/usr/libexec/java_home -V
```

Then set `JAVA_HOME` to the one you intend to use, replacing the placeholder with its path from the list
(on Linux this is typically a directory under `/usr/lib/jvm/`):

```bash
export JAVA_HOME="<path-to-your-jdk-21>/Contents/Home"
```

Check the result. It should report version 21:

```bash
"$JAVA_HOME/bin/java" -version
```

The build fails early with a clear message if it runs on an older Java version.

### 2. Create the database (macOS with Homebrew)

```bash
brew install postgresql@16
```

```bash
brew services start postgresql@16
```

Homebrew does not put this PostgreSQL version on the `PATH`, so add it for the current shell:

```bash
export PATH="$(brew --prefix postgresql@16)/bin:$PATH"
```

Create the application's own database user and database (development values, also in `application-local.yml`):

```bash
psql -d postgres -c "CREATE ROLE candidates_app WITH LOGIN PASSWORD 'candidates_local';"
```

```bash
psql -d postgres -c "CREATE DATABASE candidates OWNER candidates_app;"
```

On Linux or Windows, install PostgreSQL 16 with your package manager or installer and run the same two SQL statements.
You never create tables yourself: Flyway creates them when the app starts.

## Run the application

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

The `local` profile supplies development-only credentials. Without it the app refuses to start,
because database and user credentials have no defaults outside that profile.

The app runs on <http://localhost:8080>. To check that it is up:

```bash
curl http://localhost:8080/actuator/health
```

Optionally, load 8 sample candidates so search and filters have data to work on:

```bash
./scripts/seed-demo-data.sh
```

### Users

Development-only users from `application-local.yml`:

| User | Password | Role | Can do |
|---|---|---|---|
| `admin` | `admin-local-pass` | ADMIN | everything |
| `viewer` | `viewer-local-pass` | VIEWER | view and search only |

### Running outside a developer machine

Build the jar once:

```bash
./mvnw package
```

Then run it with real values supplied as environment variables. All of these are required except `DB_URL` and `DB_POOL_SIZE`.

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/candidates` | JDBC URL |
| `DB_USERNAME`, `DB_PASSWORD` | none (required) | Database credentials |
| `DB_POOL_SIZE` | `10` | Maximum database connections |
| `APP_ADMIN_USERNAME`, `APP_ADMIN_PASSWORD` | none (required) | ADMIN user |
| `APP_VIEWER_USERNAME`, `APP_VIEWER_PASSWORD` | none (required) | VIEWER user |

```bash
java -jar target/candidate-service-0.1.0-SNAPSHOT.jar
```

## Using the API

The easiest way to explore is **Swagger UI** at <http://localhost:8080/swagger-ui.html>.
Click **Authorize** and log in with one of the users above.

### Endpoints

| Method | Path | Role | Success | Errors |
|---|---|---|---|---|
| `POST` | `/api/v1/candidates` | ADMIN | `201` + `Location` header | `400`, `409` duplicate email |
| `GET` | `/api/v1/candidates/{id}` | VIEWER, ADMIN | `200` | `400` bad id, `404` |
| `PUT` | `/api/v1/candidates/{id}` | ADMIN | `200` | `400`, `404`, `409` |
| `DELETE` | `/api/v1/candidates/{id}` | ADMIN | `204` | `404` |
| `GET` | `/api/v1/candidates` (search) | VIEWER, ADMIN | `200` (paged) | `400` |

Every endpoint returns `401` without valid credentials and `403` when the role is not allowed.

### Search parameters (all optional, combined with AND)

| Parameter | Meaning | Example |
|---|---|---|
| `q` | Text in first name, last name, email or job title (case-insensitive) | `q=engineer` |
| `status` | One of `NEW`, `SCREENING`, `INTERVIEWING`, `OFFERED`, `HIRED`, `REJECTED` | `status=SCREENING` |
| `location` | Exact location, case-insensitive | `location=bengaluru` |
| `skills` | Candidate must have **all** listed skills (whole-word match) | `skills=java,spring` |
| `minExperience`, `maxExperience` | Years of experience, inclusive (0 to 50) | `minExperience=3` |
| `page`, `size` | Zero-based page number; size defaults to 20, maximum 100 | `page=0&size=20` |
| `sort` | `createdAt`, `updatedAt`, `firstName`, `lastName` or `yearsOfExperience`, plus `,asc` or `,desc` | `sort=lastName,asc` |

The default sort is newest first.

### Examples

Create a candidate (admin):

```bash
curl -u admin:admin-local-pass -H 'Content-Type: application/json' \
  -d '{"firstName":"Asha","lastName":"Rao","email":"asha.rao@example.com","phone":"+91 98450 11111","location":"Bengaluru","currentTitle":"Backend Engineer","yearsOfExperience":5,"skills":["java","spring"],"status":"NEW"}' \
  http://localhost:8080/api/v1/candidates
```

Search: Java developers in Bengaluru with 3 to 10 years of experience, most experienced first:

```bash
curl -u viewer:viewer-local-pass "http://localhost:8080/api/v1/candidates?skills=java&location=bengaluru&minExperience=3&maxExperience=10&sort=yearsOfExperience,desc"
```

Paged response shape:

```json
{ "content": [ { "id": 3, "firstName": "Meera", "skills": ["java", "machine-learning", "python"], "...": "..." } ],
  "page": 0, "size": 20, "totalElements": 3, "totalPages": 1 }
```

### Error format

Every error, including `401` and `403`, uses the same JSON shape (`application/problem+json`):

```json
{
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid",
  "instance": "/api/v1/candidates",
  "errors": [
    { "field": "email", "message": "must be a well-formed email address" },
    { "field": "yearsOfExperience", "message": "must be less than or equal to 50" }
  ]
}
```

Every response also has an `X-Request-Id` header. The same ID appears on every log line for that request,
so a reported problem can be traced in the logs.

## Tests

```bash
./mvnw verify
```

This runs 52 tests and needs **no running database and no Docker**: database tests start a real
embedded PostgreSQL 16 server automatically. The coverage report is written to `target/site/jacoco/index.html`.

| Test class | Level | What it proves |
|---|---|---|
| `CandidateServiceTest` | Unit (Mockito) | Business rules: normalization, duplicate email, not found, sort whitelist |
| `CandidateControllerTest` | Web layer (`@WebMvcTest`) | Status codes, validation messages, error format, roles, request ID |
| `CandidateRepositoryTest` | Database (`@DataJpaTest`) | Entity matches the Flyway schema; constraints work; cascade delete |
| `CandidateSpecificationsTest` | Database (`@DataJpaTest`) | Every filter, combined filters, wildcard escaping, paging |
| `CandidateApiIntegrationTest` | End to end (`@SpringBootTest`) | Full lifecycle with real security and PostgreSQL |

## Project structure

```
src/main/java/com/rajat/candidates/
├── controller/   CandidateController          HTTP only: validation, status codes
├── service/      CandidateService             business rules, transactions
├── repository/   CandidateRepository          Spring Data JPA
│                 CandidateSpecifications      dynamic search filters
├── model/        Candidate, CandidateStatus   JPA entity
├── dto/          request/response records, search criteria, page response
├── mapper/       CandidateMapper              entity <-> DTO, input normalization
├── exception/    GlobalExceptionHandler + custom exceptions
└── config/       SecurityConfig, RequestIdFilter, OpenApiConfig
src/main/resources/
├── application.yml, application-local.yml
└── db/migration/V1__create_candidates.sql
```
