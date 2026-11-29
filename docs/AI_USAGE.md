# AI-Assisted Development Process

> **Draft note:** this document was drafted with the AI assistant from the actual session history.
> Before submitting, review it, adjust the wording to your own, and complete the section marked **TODO**.

## Tool and setup

- **Claude Code** (model: Claude Opus 5.5) in the Claude desktop app, used as a pair programmer that can
  run commands: build, tests, `curl` against the running app, and Git.
- I made the key decisions up front. The AI proposed options with a recommendation, and I approved,
  changed or rejected them before any code was written. It then built the project step by step.

## Where and how I used AI

| Phase | What the AI did | My part |
|---|---|---|
| Requirements and plan | Read the assignment and proposed a simple layered Spring Boot design with a data model, API, test strategy and scaling notes. Plan only, no code yet | Asked for the simplest explainable architecture; changed the database and the Docker approach (see below) |
| Environment check | Checked Docker/Podman, the installed JDKs, Maven and its mirror, and the PostgreSQL install | Approved installing PostgreSQL 16 and creating a dedicated app database user |
| Design defaults | Offered recommended defaults for the remaining choices | Accepted them: HTTP Basic with two roles, package name, no Docker Compose file |
| Version research | Checked Maven Central for current release dates instead of relying on the model's memory; picked Spring Boot 4.1.3 | TODO: confirm you are comfortable explaining this choice |
| Implementation | Wrote the code in small steps (schema → CRUD → errors and search → security → docs), with one Git commit per step | TODO: review each class (see the last section) |
| Testing | Wrote 52 tests at four levels, ran them after every step, and checked the coverage report | TODO: read what the tests assert and run `./mvnw verify` yourself |
| Live verification | Ran the app against local PostgreSQL, exercised every endpoint and error case with `curl`, and read the generated SQL | TODO: run the app and try the README examples yourself |
| Documentation | Drafted the README, the design document and this document | TODO: edit for accuracy and your own wording |

## How the output was validated

AI output was treated as a draft until something objective confirmed it:

1. **Compiler, with deprecation warnings enabled.** This caught a Spring Data JPA 4 API change
   (see below).
2. **Automated tests at four levels** (`./mvnw verify`), with database tests on real PostgreSQL rather than
   an in-memory imitation.
3. **Tests designed to catch plausible-looking mistakes**:
   - `java` must not match `javascript`
   - `%` and `_` in search text must match literally
   - an email in a different case must count as a duplicate
   - an unexpected error must not leak internal details
4. **Running the real app** and calling every endpoint with `curl`: create, search, paging, update,
   delete, and the 400/401/403/404/409 responses. Data was checked to survive a restart.
5. **Reading the SQL Hibernate generated**, to confirm the claims in the design document: bind parameters
   only, an `EXISTS` sub-query for skills, and one batched query for skills instead of N+1.
6. **Library versions and APIs checked against the real artifacts** (Maven Central and the downloaded JARs),
   not against the model's memory.

## Where AI output was wrong or needed changes

These are real corrections made during development:

1. **Outdated framework version.** The first plan assumed Spring Boot 3.x. Checking Maven Central showed
   that 3.5 had its last open-source release in June 2026, so the project uses 4.1.3. Version 4.2.0 was
   avoided because it was only 10 days old.
2. **Framework API changes the model could get wrong.** Spring Boot 4 moved its test annotations to new
   packages and switched to Jackson 3 (`tools.jackson`). Instead of guessing, the import locations were
   checked in the actual JAR files before writing tests.
3. **Compile error in generated test code.** `verify(repository).delete(any())` became ambiguous because
   Spring Data JPA 4 added a `delete(DeleteSpecification)` overload. Fixed with a typed matcher,
   `any(Candidate.class)`.
4. **Inconsistent error format, found only by running the app.** `401`/`403` responses (written by the
   security filter) had different fields from all other errors. Fixed, and the test now asserts the
   fields.
5. **Untested error paths, found in the coverage report.** The database-race duplicate, the optimistic-lock
   conflict and the generic `500` handler had no tests. Tests were added, including one that checks
   internal details are not leaked.
6. **An over-claim in the AI's plan.** The plan said `@Version` means "two people editing the same
   candidate get a 409". On review, this only covers overlapping transactions; protecting users who edit
   stale data needs `ETag`/`If-Match`. The design document states the real guarantee and lists the
   rest as a next step, rather than claiming more than the code does.

## Where I did not follow the AI's recommendation

1. **Database.** The AI recommended H2 in file mode, because it needs zero setup for a reviewer.
   I chose **PostgreSQL**: it is what a real service would use, and it lets the schema use real
   constraints and functional indexes.
2. **Docker.** The AI proposed Docker Compose for the database and Testcontainers for tests. I chose
   **not to depend on Docker**. The app runs against a locally installed PostgreSQL, and tests use an
   embedded PostgreSQL. As a result, `./mvnw verify` works on any machine with only a JDK.
3. **Keeping it simple.** I asked for the simplest explainable architecture. That ruled out the more
   elaborate options the AI listed: MapStruct, PATCH, Querydsl, Lombok, a search engine, and
   HTTP-level ETags. They are documented as future steps instead.

## TODO: my own review notes

Add a few concrete notes in your own words before submitting, for example:

- the parts I read most carefully, and why;
- anything I changed by hand after reviewing the AI's code;
- a small change I made myself to check my understanding (for example adding a filter or a field).
