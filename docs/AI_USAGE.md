# AI Usage

## Tool

Claude Code, Anthropic's coding assistant (Claude Opus 5.5 and Claude Fable 5.2 models). It can read
and edit the project, run the build and tests, call the running application and use Git.

## Where and how AI was used

| Area | How AI was used |
|---|---|
| Planning | Turned the requirements into a design: layers, data model, endpoints, test levels |
| Version selection | Looked up current release dates on Maven Central for Spring Boot and the libraries |
| Code | Wrote the entity, repository, service, controller, error handling and the database migration |
| Tests | Wrote the 34 tests at four levels: unit, web, database and end to end |
| Verification | Ran the build, started the application and called every endpoint |
| Documentation | Drafted the README, the design document and this document |

## How the output was validated

- **Compiler and build:** every change was compiled and built with `./mvnw verify`.
- **Automated tests:** 34 tests, with the database tests running on a real PostgreSQL instead of an
  in-memory substitute. A one-off coverage run showed the tests execute 125 of the 127 lines of
  application code.
- **Running the application:** every endpoint was called with valid and invalid requests (50 checks),
  comparing each status code and response body with the expected result.
- **Generated SQL:** the SQL Hibernate produced was read in the log to confirm bind parameters, the
  `EXISTS` sub-query for the skill filter, and a single query for the skills of a page.
- **Library versions and APIs:** checked against Maven Central and the actual JAR files, not against
  the model's memory.
- **Unused code:** the code was scanned for unused imports, methods, fields and classes.

## Changes made to the AI output

1. **Scope reduced.** The first version included login with roles, a request-ID logging filter, a
   dynamic query builder, a sort whitelist and a mapper class: 21 classes, about 1,100 lines and 52
   tests. It was cut to 12 classes, about 530 lines and 34 tests.
2. **Framework version corrected.** The first plan assumed Spring Boot 3.x. The project uses 4.1.3,
   because 3.5 was at the end of its open-source support.
3. **Compile error fixed.** A generated test called `delete(any())`, which is ambiguous in Spring
   Data JPA 4. It was replaced with a typed matcher, `any(Candidate.class)`.
4. **Missing tests added.** The first tests did not cover a duplicate email caught only by the
   database, or the generic `500` response.
5. **Inaccurate claim removed.** The plan said a version column would stop two people overwriting
   each other's edits. It only covered saves at the same instant, so the feature was removed and the
   real behaviour is listed under "Known limitations" in the design document.
6. **Unused code removed.** An exception message that was never read and a redundant test dependency.

## AI suggestions that were not used

| Suggestion | Used instead | Reason |
|---|---|---|
| H2 file database | PostgreSQL | Real constraints and indexes, and the same engine in tests and at runtime |
| Docker Compose and Testcontainers | Local PostgreSQL; embedded PostgreSQL for tests | The build and tests run with only a JDK |
| Login, request tracing, optimistic locking and similar extras | Left out | Not required; listed in the design document as next steps |
