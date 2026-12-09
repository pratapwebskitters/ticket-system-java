# Test Cases — Phase 1

Priority: **Must** = required for done. **Should** = add if time allows.
Name each test with `@DisplayName("TC-XXX-NN: ...")` so results map back to this file.

## Test layers
| Layer | Annotation / tool | Covers |
|---|---|---|
| Unit | JUnit 5 + Mockito | `TicketService` rules (no Spring context) |
| Repository | `@DataJpaTest` on H2 | queries, filters, timestamps |
| Web | `@WebMvcTest` + MockMvc, mocked service | JSON, status codes, validation, errors |
| Integration | `@SpringBootTest` + `@AutoConfigureMockMvc` on H2 | full flow end to end |

Test profile: H2 in PostgreSQL mode, Flyway enabled, `ddl-auto=validate`.

---

## A. Service unit tests (TC-SVC)
| ID | Scenario | Expected | Pri |
|---|---|---|---|
| TC-SVC-01 | Create with only required fields | status `OPEN`, priority `MEDIUM`, category `OTHER`, saved once | Must |
| TC-SVC-02 | Create with explicit priority/category/assignee | values kept | Must |
| TC-SVC-03 | Create with title `"  Login bug  "` | saved title is `"Login bug"` | Must |
| TC-SVC-04 | Get existing id | returns ticket | Must |
| TC-SVC-05 | Get missing id | throws `TicketNotFoundException` | Must |
| TC-SVC-06 | Update an `OPEN` ticket | fields replaced, `updatedAt` changes, `createdAt`, `status`, `requesterEmail` unchanged | Must |
| TC-SVC-07 | Update a `CLOSED` ticket | throws `InvalidTicketOperationException` | Must |
| TC-SVC-08 | Update missing id | throws `TicketNotFoundException` | Must |
| TC-SVC-09 | Status `OPEN` -> `IN_PROGRESS` | allowed | Must |
| TC-SVC-10 | Status `OPEN` -> `CLOSED` | allowed | Must |
| TC-SVC-11 | Status `IN_PROGRESS` -> `RESOLVED` | allowed | Must |
| TC-SVC-12 | Status `IN_PROGRESS` -> `OPEN` | allowed | Should |
| TC-SVC-13 | Status `RESOLVED` -> `CLOSED` | allowed | Must |
| TC-SVC-14 | Status `RESOLVED` -> `OPEN` (reopen) | allowed | Must |
| TC-SVC-15 | Status `OPEN` -> `RESOLVED` | throws `InvalidTicketOperationException`, message names both statuses | Must |
| TC-SVC-16 | Status `CLOSED` -> any (parameterized over all 4) | always throws | Must |
| TC-SVC-17 | Status to same value (`OPEN` -> `OPEN`) | throws | Must |
| TC-SVC-18 | Status change updates `updatedAt` | newer than before | Should |
| TC-SVC-19 | Delete existing | repository `deleteById` called | Must |
| TC-SVC-20 | Delete missing | throws `TicketNotFoundException` | Must |

## B. Repository tests (TC-REPO)
| ID | Scenario | Expected | Pri |
|---|---|---|---|
| TC-REPO-01 | Save a ticket | id generated, `createdAt`/`updatedAt` set and equal | Must |
| TC-REPO-02 | Update and save | `updatedAt` later than `createdAt`, `createdAt` unchanged | Must |
| TC-REPO-03 | Filter by status | only matching rows | Must |
| TC-REPO-04 | Filter by priority + category | AND logic | Must |
| TC-REPO-05 | `q` search is case-insensitive "contains" on title | `"LOGIN"` finds `"Cannot login"` | Must |
| TC-REPO-06 | No filters | all rows, paged | Must |
| TC-REPO-07 | Paging: 25 rows, size 10, page 2 | 5 rows, `totalElements=25`, `totalPages=3` | Must |
| TC-REPO-08 | Sort by `createdAt` desc / `title` asc | correct order | Should |
| TC-REPO-09 | Flyway schema matches entities | context starts with `ddl-auto=validate` | Must |

## C. Web layer tests (TC-API)
| ID | Request | Expected | Pri |
|---|---|---|---|
| TC-API-01 | `POST /api/tickets` valid body | `201`, `Location` header, JSON has `id`, `status=OPEN` | Must |
| TC-API-02 | POST missing `title` | `400`, `errors.title` present | Must |
| TC-API-03 | POST title of 2 chars | `400`, `errors.title` | Must |
| TC-API-04 | POST title of 121 chars | `400` | Must |
| TC-API-05 | POST blank description `"   "` | `400`, `errors.description` | Must |
| TC-API-06 | POST description 4001 chars | `400` | Should |
| TC-API-07 | POST invalid email `"abc"` | `400`, `errors.requesterEmail` | Must |
| TC-API-08 | POST missing email | `400` | Must |
| TC-API-09 | POST `priority: "SUPER"` | `400` | Must |
| TC-API-10 | POST malformed JSON | `400` ProblemDetail (not a 500) | Must |
| TC-API-11 | POST body includes `"status":"CLOSED"` | `201`, status is still `OPEN` | Must |
| TC-API-12 | `GET /api/tickets/{id}` existing | `200`, all fields | Must |
| TC-API-13 | GET missing id | `404`, `application/problem+json` | Must |
| TC-API-14 | `GET /api/tickets/abc` | `400` | Must |
| TC-API-15 | `GET /api/tickets` default | `200`, page shape has `content,page,size,totalElements,totalPages` | Must |
| TC-API-16 | GET with `status=OPEN&priority=HIGH` | params passed to service, `200` | Must |
| TC-API-17 | GET `status=WRONG` | `400` | Must |
| TC-API-18 | GET `size=101` | `400` | Must |
| TC-API-19 | GET `size=0` or `page=-1` | `400` | Must |
| TC-API-20 | GET `sort=password,asc` | `400` | Must |
| TC-API-21 | `PUT /api/tickets/{id}` valid | `200`, updated fields | Must |
| TC-API-22 | PUT missing `priority` | `400` | Must |
| TC-API-23 | PUT on CLOSED ticket (service throws) | `409` | Must |
| TC-API-24 | PUT missing id | `404` | Must |
| TC-API-25 | `PATCH .../status` valid | `200`, new status | Must |
| TC-API-26 | PATCH invalid transition (service throws) | `409`, `detail` mentions statuses | Must |
| TC-API-27 | PATCH `status: "DONE"` | `400` | Must |
| TC-API-28 | PATCH missing body / missing `status` | `400` | Must |
| TC-API-29 | PATCH missing id | `404` | Must |
| TC-API-30 | `DELETE /api/tickets/{id}` | `204`, empty body | Must |
| TC-API-31 | DELETE missing id | `404` | Must |
| TC-API-32 | Any error response | has `status`, `title`, `detail`; no stack trace text | Must |

## D. Integration tests (TC-INT) — full stack on H2
| ID | Scenario | Expected | Pri |
|---|---|---|---|
| TC-INT-01 | Create -> get -> list | created ticket appears everywhere with same data | Must |
| TC-INT-02 | Full lifecycle: create, `IN_PROGRESS`, `RESOLVED`, `CLOSED` | each step `200`, final `CLOSED` | Must |
| TC-INT-03 | Closed ticket: PUT -> `409`, PATCH status -> `409` | state unchanged | Must |
| TC-INT-04 | Reopen: `RESOLVED` -> `OPEN` then edit | allowed | Should |
| TC-INT-05 | Create 3 tickets with different priority; filter `priority=URGENT` | only URGENT returned | Must |
| TC-INT-06 | `q=login` search | only matching titles | Must |
| TC-INT-07 | Delete then get | `404` | Must |
| TC-INT-08 | `GET /actuator/health` | `200`, `UP` | Must |
| TC-INT-09 | Concurrency smoke: create 20 tickets in a loop | 20 distinct ids | Should |
| TC-INT-10 | Whitespace title `"  Hi  "` (2 chars after trim) | `400` | Must |

## E. Manual checks against real PostgreSQL (after `./mvnw spring-boot:run`)
| ID | Step | Expected |
|---|---|---|
| TC-MAN-01 | Start app with `dev` profile | starts, Flyway runs `V1`, no errors |
| TC-MAN-02 | `psql -d ticketdb -c "\dt"` | tables `tickets` and `flyway_schema_history` |
| TC-MAN-03 | `curl` create, get, patch status, delete (see README) | all succeed |
| TC-MAN-04 | Restart app | data still there; Flyway does not re-run `V1` |
| TC-MAN-05 | Stop PostgreSQL, call API | clean `500` ProblemDetail, no stack trace in body |

## Coverage target
All **Must** cases implemented. Service package line coverage of 90% or more is a nice-to-have, not a blocker.
