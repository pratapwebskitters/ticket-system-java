# Codex Prompts — Phase 1, step by step

How to use:
1. One prompt = one Codex thread (or one task). Paste, let it finish, **review the diff**, run `./mvnw test`, commit, then move on.
2. Commit after every step: `git add -A && git commit -m "step N: ..."`.
3. If Codex asks for approval to run Maven or access the network, approve it (Maven must download dependencies the first time).
4. Never skip the review. You are learning Java, so ask Codex to explain anything you do not understand (Prompt 9).

---

## Prompt 0 — Orient (plan only, no code)
```
Read AGENTS.md, docs/REQUIREMENTS.md and docs/TEST_CASES.md.
Do NOT write or change any files yet.
Give me:
1. A short summary of what we are building (5 lines max).
2. The list of classes/files you plan to create, grouped by package.
3. The order you would build them in.
4. Any requirement that is unclear or contradictory. Ask me before assuming.
```
Check: the plan matches the package layout and does not mention AI or security.

## Prompt 1 — Scaffold the project
```
Follow AGENTS.md and docs/REQUIREMENTS.md.
Create the Maven project skeleton for a Spring Boot 4.x app on Java 21:
- pom.xml with groupId com.example, artifactId ticket-system, only these dependencies: Web MVC, Data JPA, Validation, Actuator, Flyway (with its PostgreSQL support), PostgreSQL driver, H2 (test scope), and the Spring Boot test starters. No Lombok.
- Maven Wrapper (mvnw) so I can run ./mvnw without a global Maven.
- Main class com.example.ticketsystem.TicketSystemApplication.
- src/main/resources/application.yml (common settings, ddl-auto=validate, actuator exposes only health).
- application-dev.yml: PostgreSQL via env vars DB_URL, DB_USER, DB_PASSWORD with defaults from the requirements.
- src/test/resources/application-test.yml: H2 in PostgreSQL mode, Flyway enabled, ddl-auto=validate.
- .gitignore for Java/Maven/IDE files (target/, .idea/, .vscode/, *.iml, .DS_Store).
- One smoke test that checks the Spring context loads on the test profile.
Then run ./mvnw test and show me the result. Do not create entities, services or controllers yet.
```
Check: `./mvnw test` is green. If Codex says it cannot download dependencies, run `./mvnw test` yourself in your own Terminal once, then continue.

## Prompt 2 — Database schema, entity, repository
```
Implement the data layer from docs/REQUIREMENTS.md section 4:
- Flyway migration src/main/resources/db/migration/V1__create_tickets_table.sql (must work on both PostgreSQL and H2; include the 4 indexes).
- Enums TicketStatus, TicketPriority, TicketCategory in package model.
- Entity Ticket (no Lombok): explicit getters, protected no-arg constructor for JPA, @Enumerated(EnumType.STRING), Instant timestamps set in @PrePersist and @PreUpdate.
- TicketRepository extending JpaRepository, plus support for filtering by status, priority, category and a case-insensitive "title contains" search, combined with AND and pageable (use JpaSpecificationExecutor with a small TicketSpecifications class).
Then write the repository tests TC-REPO-01 to TC-REPO-09 from docs/TEST_CASES.md using @DataJpaTest. Put the test ID in each @DisplayName.
Run ./mvnw test and fix failures. Report which test IDs pass.
```
Check: schema lives only in the Flyway file; `ddl-auto` is still `validate`.

## Prompt 3 — Service and business rules
```
Implement the service layer (requirements FR-1, FR-4, FR-5, FR-6 and the status transition table):
- DTOs as Java records in package dto: CreateTicketRequest, UpdateTicketRequest, UpdateStatusRequest, TicketResponse, PageResponse<T>. Add Bean Validation annotations exactly as the requirements say (trim handling happens in the service).
- Exceptions TicketNotFoundException and InvalidTicketOperationException in package exception.
- TicketService (constructor injection, @Transactional where needed) with create, getById, search, update, changeStatus, delete.
- Keep the allowed-transitions table in one clear place (for example a method or Map in TicketStatus), not scattered across if-statements.
Then write unit tests TC-SVC-01 to TC-SVC-20 with JUnit Jupiter (version managed by Spring Boot, currently 6) + Mockito (no Spring context). Use @ParameterizedTest where it fits (TC-SVC-16).
Run ./mvnw test and report passing test IDs.
```
Check: the transition rules are in one place and match the table in the requirements.

## Prompt 4 — Controller and error handling
```
Implement the web layer (requirements FR-1 to FR-7, section 6 response shapes):
- TicketController at /api/tickets with the six endpoints. Return 201 with a Location header on create, 204 on delete.
- GET /api/tickets: parse status, priority, category, q, page, size, sort. Enforce size 1-100, page >= 0, and the allowed sort fields (createdAt, updatedAt, title). Return 400 for anything invalid, including bad enum values and non-numeric ids.
- GlobalExceptionHandler (@RestControllerAdvice) returning ProblemDetail: 400 (validation with an errors map, malformed JSON, type mismatch), 404, 409, and a generic 500 that never leaks stack traces or SQL.
Then write web tests TC-API-01 to TC-API-32 with @WebMvcTest and a mocked TicketService. Put the test ID in each @DisplayName.
Run ./mvnw test and report passing test IDs.
```
Check: every error response is `application/problem+json`.

## Prompt 5 — Integration tests
```
Write the integration tests TC-INT-01 to TC-INT-10 from docs/TEST_CASES.md using @SpringBootTest, @AutoConfigureMockMvc and the test profile (H2). Reset data between tests. No mocks here: the whole stack runs.
Run ./mvnw test. If a test fails, decide whether the test or the code is wrong by checking docs/REQUIREMENTS.md, and tell me which one you changed and why.
```

## Prompt 6 — Run against real PostgreSQL (do the setup first; see chat guide)
```
I now have PostgreSQL running locally with database ticketdb, user ticket_user, password ticket_pass.
1. Start the app with the dev profile: ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
2. Confirm in the logs that Flyway ran V1 and the app started on port 8080.
3. Run the manual checks TC-MAN-01 to TC-MAN-04 using curl and psql, and show me each command and its output.
If something fails, diagnose it and fix the cause. Do not weaken validation or switch ddl-auto to update.
```
Note: if Codex cannot reach your local PostgreSQL from its sandbox, run these commands yourself in Terminal and paste any errors back.

## Prompt 7 — README
```
Create README.md with: what the project is, prerequisites (Java 21, PostgreSQL), how to create the database and user, how to run the tests, how to run the app, and a curl example for each endpoint (create, get, list with filters, update, change status, delete), plus the error format. Keep it short and accurate: verify each curl command against the running app.
```

## Prompt 8 — Review pass (fresh thread)
```
Review the whole project against AGENTS.md and docs/REQUIREMENTS.md section 8 (acceptance criteria). Do not change code yet.
List: (1) any requirement not implemented, (2) any Must test case from docs/TEST_CASES.md that is missing, (3) violations of the AGENTS.md rules (Lombok, field injection, entities in controllers, secrets), (4) the three riskiest places in the code. Then wait for my approval before fixing anything.
```

## Prompt 9 — Learning helper (use any time)
```
Explain the file <path> to me like I know Python, PHP and JavaScript but I am new to Java. Go through it class by class and method by method. Point out every annotation and say what it does. Do not change any files.
```

## Troubleshooting prompts
- Tests fail:
  ```
  ./mvnw test fails. Show the first failing test and the root cause from the stack trace. Fix the cause with the smallest change. Do not delete or weaken tests. Re-run and report.
  ```
- Scope creep (Codex added extras):
  ```
  You added things not in docs/REQUIREMENTS.md (list them). Revert everything outside Phase 1 scope, keep only what the requirements ask for, and re-run ./mvnw test.
  ```
- Context lost in a new thread:
  ```
  Read AGENTS.md and docs/*.md, then run ./mvnw test and tell me which test IDs from docs/TEST_CASES.md exist and pass, and which are missing. Do not change files.
  ```

## Phase 1 completion checklist
- [ ] `./mvnw test` green, all Must IDs present
- [ ] App runs on PostgreSQL, curl calls work
- [ ] Flyway owns the schema, `ddl-auto=validate`
- [ ] README verified, `.gitignore` correct, no secrets committed
- [ ] You can explain each layer (controller, service, repository, entity, DTO) in your own words
