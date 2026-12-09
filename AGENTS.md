# AGENTS.md — Ticket System (Phase 1)

Read this file and `docs/REQUIREMENTS.md` before changing anything.
`docs/TEST_CASES.md` is the source of truth for tests.

## Project
AI-ready helpdesk ticket system. **Phase 1 = plain CRUD REST API. No AI code yet.**
Owner is learning Java: keep code simple, readable, and commented where the "why" is not obvious.

## Stack
- Java 21, Maven (use the Maven Wrapper: `./mvnw`)
- Spring Boot 4.x (latest stable 4.x), Spring Web MVC, Spring Data JPA, Bean Validation, Actuator
- Flyway for schema migrations (Hibernate `ddl-auto=validate`, never `update`/`create`)
- PostgreSQL for dev/run, H2 (PostgreSQL mode) for tests
- JUnit Jupiter (version managed by Spring Boot, currently 6), Mockito, MockMvc, AssertJ
- Do NOT use Lombok. Use Java `record` for DTOs.

## Package layout (base package `com.example.ticketsystem`)
- `controller`  – REST endpoints only, no business logic
- `service`     – business rules, transactions
- `repository`  – Spring Data JPA interfaces
- `model`       – JPA entities and enums
- `dto`         – request/response records
- `exception`   – custom exceptions + one `@RestControllerAdvice`

## Rules
1. Never return JPA entities from controllers; map to DTOs.
2. Constructor injection only (no `@Autowired` on fields).
3. Errors use RFC 9457 `ProblemDetail`; validation errors add an `errors` map (field -> message).
4. No secrets in the repo. DB settings come from environment variables with safe local defaults in `application-dev.yml`.
5. Do not add dependencies beyond those listed without asking.
6. Make small, reviewable changes. One feature per task.
7. Do not modify files under `docs/` unless asked.

## Commands
- Run tests:  `./mvnw test`
- Run app:    `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
- Package:    `./mvnw clean package`

## Definition of done (every task)
- Code compiles and `./mvnw test` passes.
- New behaviour is covered by tests from `docs/TEST_CASES.md` (reference the case ID in the test's `@DisplayName`, e.g. `TC-API-03: ...`).
- Summarize what changed, which test IDs are covered, and anything left undone.
