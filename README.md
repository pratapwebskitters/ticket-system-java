# Ticket System

A Spring Boot REST API for creating, retrieving, searching, updating, closing, and deleting helpdesk tickets. PostgreSQL stores tickets, and Flyway manages the schema. Phase 1 covers the REST API. Authentication, a frontend, and AI features are planned for later phases.

## Prerequisites

- Java 21
- A running PostgreSQL server and the `psql` client
- `curl` for trying the API

The repository includes the Maven Wrapper.

## Set up PostgreSQL

Connect to your local server as a role that can create roles and databases:

```sh
psql -h localhost -d postgres
```

In `psql`, create the application role and database. If either already exists, skip its creation command and use the existing role's password. The role needs to own the database for this setup.

```sql
CREATE ROLE ticket_user LOGIN;
\password ticket_user
CREATE DATABASE ticketdb OWNER ticket_user;
\q
```

## Run the app

From the project directory, set the connection variables and start the `dev` profile. Enter the password you set in `psql` when prompted.

```sh
export DB_URL='jdbc:postgresql://localhost:5432/ticketdb'
export DB_USER='ticket_user'
printf 'Database password: '
read -rs DB_PASSWORD
printf '\n'
export DB_PASSWORD

./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Flyway creates the schema on the first start. Hibernate validates it on each start. The API is available at `http://localhost:8080`.

## Run tests

```sh
./mvnw test
```

The tests use an in-memory H2 database in PostgreSQL compatibility mode. They can run with PostgreSQL stopped.

## API examples

Run these examples in a second terminal. The create command returns `201 Created`, a `Location` header, and the ticket JSON.

### Create a ticket

```sh
BASE_URL=http://localhost:8080
curl -i -X POST "$BASE_URL/api/tickets" \
  -H 'Content-Type: application/json' \
  -d '{"title":"Cannot log in","description":"The reset email never arrives.","requesterEmail":"asha@example.com","priority":"HIGH","category":"ACCOUNT"}'
```

Enter the ID returned by create to use the same ticket in the remaining commands.

```sh
printf 'Created ticket ID: '
read -r TICKET_ID
```

### Get a ticket

```sh
curl -i "$BASE_URL/api/tickets/$TICKET_ID"
```

### List and search tickets

```sh
curl -i -G "$BASE_URL/api/tickets" \
  --data-urlencode 'status=OPEN' \
  --data-urlencode 'priority=HIGH' \
  --data-urlencode 'category=ACCOUNT' \
  --data-urlencode 'q=log in' \
  --data-urlencode 'page=0' \
  --data-urlencode 'size=10' \
  --data-urlencode 'sort=createdAt,desc'
```

Filters combine with AND. `q` searches titles. Pagination is zero-based, with a default size of 20 and a maximum of 100. Sort fields are `createdAt`, `updatedAt`, and `title`. The default sort is `createdAt,desc`. A provided field without a direction uses ascending order.

### Update a ticket

PUT replaces the editable fields. Title, description, priority, and category are required. Omitting the optional assignee clears it.

```sh
curl -i -X PUT "$BASE_URL/api/tickets/$TICKET_ID" \
  -H 'Content-Type: application/json' \
  -d '{"title":"Cannot log in","description":"The reset email still never arrives.","priority":"URGENT","category":"ACCOUNT","assignee":"Sam"}'
```

### Change ticket status

```sh
curl -i -X PATCH "$BASE_URL/api/tickets/$TICKET_ID/status" \
  -H 'Content-Type: application/json' \
  -d '{"status":"IN_PROGRESS"}'
```

### Delete a ticket

This permanently deletes the example ticket and returns `204 No Content`.

```sh
curl -i -X DELETE "$BASE_URL/api/tickets/$TICKET_ID"
```

### Check application health

```sh
curl -i "$BASE_URL/actuator/health"
```

When the app and database are healthy, the response is `200 OK` and includes `"status":"UP"`.

## Errors

Errors use RFC 9457 Problem Details with media type `application/problem+json`. A `400` includes an `errors` map when a field or parameter can be identified. Missing tickets return `404` and invalid ticket operations return `409`. Unexpected failures return a generic `500` response.

For example, `GET /api/tickets/abc` returns:

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "Invalid request parameter",
  "errors": {
    "id": "Invalid value"
  }
}
```

## Status transitions

New tickets start as `OPEN`. A request to keep the current status returns `409`.

| Current status | Allowed next statuses |
| --- | --- |
| `OPEN` | `IN_PROGRESS`, `CLOSED` |
| `IN_PROGRESS` | `RESOLVED`, `OPEN` |
| `RESOLVED` | `CLOSED`, `OPEN` |
| `CLOSED` | None |

## Design notes

- Update, status change, and delete acquire a row lock for the duration of the transaction so another write cannot invalidate the status check.
- Successful updates and status changes advance `updatedAt` at database microsecond precision. When the clock is at or behind the previous value, the app adds one microsecond to that value. This also makes an identical PUT advance the timestamp.
- Every list sort adds `id` as a tie-breaker in the same direction to keep the order deterministic for tickets with equal primary sort values.
- Case-insensitive title search uses the database's case folding. H2 and PostgreSQL can match non-ASCII text differently depending on collation. The search treats `%`, `_`, and `!` as literal characters.
