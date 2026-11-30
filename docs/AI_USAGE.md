# AI-Assisted Development Process

> **Draft note:** this document was drafted with the AI assistant from the actual session history.
> Before submitting, review it, adjust the wording to your own, and complete the items marked **TODO**.

## Tool and setup

- **Claude Code** in the Claude desktop app, used as a pair programmer that can run commands: build,
  tests, `curl` against the running app, and Git. The first version was built with the Claude Opus 5.5
  model and the simplification with Claude Fable 5.2.
- The AI proposed options with a recommendation, and I approved, changed or rejected them.

## Where and how I used AI

| Phase | What the AI did | My part |
|---|---|---|
| Requirements and plan | Read the assignment and proposed a layered Spring Boot design with a data model, API, test strategy and scaling notes. Plan only, no code yet | Asked for the simplest explainable architecture; changed the database and the Docker approach (see below) |
| Environment check | Checked Docker, the installed JDKs, Maven and the PostgreSQL install | Approved installing PostgreSQL 16 and creating a separate database user for the app |
| Version research | Checked Maven Central for current release dates instead of relying on the model's memory; picked Spring Boot 4.1.3 | TODO: confirm you are comfortable explaining this choice |
| First implementation | Wrote the code in small steps with one Git commit per step | Looked at the result and decided it was more code than I could comfortably explain (see "Where I did not follow") |
| Simplification | Removed what the assignment did not ask for and rewrote the search as one query | Asked for less and simpler code that I can explain line by line |
| Testing | Wrote tests at four levels and ran them after every change (34 in the final version) | TODO: read what the tests assert and run `./mvnw verify` yourself |
| Live verification | Ran the app against local PostgreSQL, called every endpoint and error case with `curl`, and read the generated SQL | TODO: run the app and try the README examples yourself |
| Documentation | Drafted the README, the design document and this document | TODO: edit for accuracy and your own wording |

## How the output was validated

AI output was treated as a draft until something objective confirmed it:

1. **The compiler.** It caught a Spring Data JPA 4 API change (see below).
2. **Automated tests at four levels** (`./mvnw verify`), with the database tests on a real PostgreSQL
   rather than an in-memory imitation.
3. **Tests written to catch plausible-looking mistakes**:
   - `java` must not match `javascript`
   - an email in a different case must count as a duplicate
   - a search with no filters must work (null parameters are a known trouble spot with PostgreSQL)
   - an unexpected error must not leak internal details
4. **Running the real app** and calling every endpoint with `curl`: create, search, paging, update,
   delete, and the 400/404/409 responses.
5. **Reading the SQL Hibernate generated**, to confirm the claims in the design document: bind parameters
   only, an `EXISTS` sub-query for the skill filter, and one query for the skills of a whole page.
6. **Library versions and APIs checked against the real artifacts** (Maven Central and the downloaded JARs),
   not against the model's memory.

## Where AI output was wrong or needed changes

These are real corrections made during development:

1. **Over-engineering.** The first version worked, but it had much more than the assignment asked for:
   login with two roles, a request-ID logging filter, custom security error bodies, a dynamic query
   builder, a sort whitelist, a mapper class and coverage tooling. It came to 21 classes and about
   1,100 lines, with 52 tests. I had it cut down to 12 classes and about 540 lines, with 34 tests.
   Everything removed is listed in the design document under "Left out on purpose".
2. **Outdated framework version.** The first plan assumed Spring Boot 3.x. Checking Maven Central showed
   that 3.5 had its last open-source release in June 2026, so the project uses 4.1.3. Version 4.2.0 was
   avoided because it was only 10 days old.
3. **Framework API changes the model could get wrong.** Spring Boot 4 moved its test annotations to new
   packages. Instead of guessing, the import locations were checked in the actual JAR files.
4. **Compile error in generated test code.** `verify(repository).delete(any())` was ambiguous because
   Spring Data JPA 4 added a second `delete` method. Fixed with a typed matcher, `any(Candidate.class)`.
5. **Untested error paths.** The first tests did not cover a duplicate caught only by the database or the
   generic `500` response. Tests were added, including one that checks internal details are not leaked.
6. **An over-claim in the AI's plan.** The plan said a version column means "two people editing the same
   candidate get a 409". On review, it only covered two saves at the same instant, not a person saving
   stale data. The feature was removed in the simplification, and the design document states the real
   behaviour (the last save wins) instead of claiming more than the code does.

## Where I did not follow the AI's recommendation

1. **Database.** The AI recommended H2 in file mode, because it needs zero setup for a reviewer.
   I chose **PostgreSQL**: it is what a real service would use, and it has real constraints and indexes.
2. **Docker.** The AI proposed Docker Compose for the database and Testcontainers for tests. I chose
   **not to depend on Docker**. The app runs against a locally installed PostgreSQL, and tests start
   their own PostgreSQL. As a result, `./mvnw verify` works on any machine with only a JDK.
3. **Scope.** The AI's default was to add security, logging filters and other production features.
   I decided the submission should contain only what the assignment asks for, written so that I can
   explain every line, with the rest described in the design document as next steps.

## TODO: my own review notes

Add a few concrete notes in your own words before submitting, for example:

- the parts I read most carefully, and why;
- anything I changed by hand after reviewing the AI's code;
- a small change I made myself to check my understanding (for example adding a filter or a field).
