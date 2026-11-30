# Candidate Service

A REST API to **create, view, update, delete, search and filter candidates**, built with
Java 21, Spring Boot 4.1 and PostgreSQL.

- Design, trade-offs and scaling plan: [docs/DESIGN.md](docs/DESIGN.md)
- How AI was used: [docs/AI_USAGE.md](docs/AI_USAGE.md)

## What it does

| Requirement | How it is met |
|---|---|
| Create / view / update / delete | `POST`, `GET`, `PUT`, `DELETE` on `/api/v1/candidates` |
| Search | `q` parameter: case-insensitive text search on name and email |
| Filter on multiple criteria | `status`, `location`, `skill`, `minExperience`, `maxExperience`, combined with AND |
| Invalid input and errors | Validation annotations on the request, and one JSON error format for every error |
| Persistence | PostgreSQL. The tables are created by a Flyway migration |
| Automated tests | 34 tests: unit, web layer, database and end-to-end. No Docker needed |
| API documentation | Swagger UI at `/swagger-ui.html` |

The code is small on purpose: 12 classes in three layers (controller → service → repository).

## Prerequisites

| Tool | Version | Notes |
|---|---|---|
| JDK | 21 | Maven itself is not needed: the project includes the Maven wrapper (`./mvnw`) |
| PostgreSQL | 16 (tested) | Only needed to **run** the app. Tests start their own PostgreSQL |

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

Create a database user and a database for the application. These are local development values and match
the defaults in `application.yml`:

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
./mvnw spring-boot:run
```

The app runs on <http://localhost:8080>. Optionally, load 8 sample candidates so search and filters have
data to work on:

```bash
./scripts/seed-demo-data.sh
```

To use a different database, set these environment variables before starting:

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/candidates` | JDBC URL |
| `DB_USERNAME` | `candidates_app` | Database user |
| `DB_PASSWORD` | `candidates_local` | Database password |

## Using the API

The easiest way to explore is **Swagger UI** at <http://localhost:8080/swagger-ui.html>.

### Endpoints

| Method | Path | Success | Errors |
|---|---|---|---|
| `POST` | `/api/v1/candidates` | `201` + `Location` header | `400` invalid input, `409` duplicate email |
| `GET` | `/api/v1/candidates/{id}` | `200` | `404` not found |
| `PUT` | `/api/v1/candidates/{id}` | `200` | `400`, `404`, `409` |
| `DELETE` | `/api/v1/candidates/{id}` | `204` | `404` |
| `GET` | `/api/v1/candidates` (search) | `200` (one page) | `400` |

### Search parameters (all optional, combined with AND)

| Parameter | Meaning | Example |
|---|---|---|
| `q` | Text in the name or email (case-insensitive) | `q=asha` |
| `status` | One of `NEW`, `SCREENING`, `INTERVIEWING`, `OFFERED`, `HIRED`, `REJECTED` | `status=SCREENING` |
| `location` | Exact location, case-insensitive | `location=bengaluru` |
| `skill` | Candidate must have this skill (`java` does not match `javascript`) | `skill=java` |
| `minExperience`, `maxExperience` | Years of experience, inclusive | `minExperience=3` |
| `page`, `size` | Page number starting at 0; size defaults to 20, maximum 100 | `page=0&size=20` |

Results are sorted newest first.

### Examples

Create a candidate:

```bash
curl -H 'Content-Type: application/json' \
  -d '{"firstName":"Asha","lastName":"Rao","email":"asha.rao@example.com","phone":"+91 98450 11111","location":"Bengaluru","yearsOfExperience":5,"skills":["java","spring"],"status":"NEW"}' \
  http://localhost:8080/api/v1/candidates
```

Search: Java developers in Bengaluru with 3 to 10 years of experience:

```bash
curl "http://localhost:8080/api/v1/candidates?skill=java&location=bengaluru&minExperience=3&maxExperience=10"
```

Response shape for a search:

```json
{ "content": [ { "id": 3, "firstName": "Meera", "skills": ["java", "machine-learning", "python"], "...": "..." } ],
  "page": 0, "size": 20, "totalElements": 3, "totalPages": 1 }
```

### Error format

Every error uses the same JSON shape (`application/problem+json`). Validation errors also list each
invalid field:

```json
{
  "status": 400,
  "title": "Bad Request",
  "detail": "Validation failed",
  "instance": "/api/v1/candidates",
  "errors": {
    "email": "must be a well-formed email address",
    "yearsOfExperience": "must be less than or equal to 50"
  }
}
```

## Tests

```bash
./mvnw verify
```

This runs 34 tests and needs **no running database and no Docker**: the database tests start a real
PostgreSQL 16 server automatically.

| Test class | Level | What it proves |
|---|---|---|
| `CandidateServiceTest` | Unit (Mockito) | Business rules: lowercase email and skills, duplicate email, not found, page size cap |
| `CandidateControllerTest` | Web layer (`@WebMvcTest`) | URLs, status codes, validation messages, error format |
| `CandidateRepositoryTest` | Database (`@DataJpaTest`) | Every search filter alone and combined, paging, unique email |
| `CandidateApiIntegrationTest` | End to end (`@SpringBootTest`) | Create → read → search → update → delete on the whole app |

## Project structure

```
src/main/java/com/rajat/candidates/
├── CandidateApplication                      starts Spring Boot
├── controller/  CandidateController          HTTP only: URLs, validation, status codes
├── service/     CandidateService             business rules and transactions
├── repository/  CandidateRepository          database access, including the search query
├── model/       Candidate, CandidateStatus   the database entity
├── dto/         CandidateRequest, CandidateResponse, PageResponse   the JSON going in and out
└── exception/   GlobalExceptionHandler, CandidateNotFoundException, DuplicateEmailException
src/main/resources/
├── application.yml
└── db/migration/V1__create_candidates.sql    the tables and indexes
```
