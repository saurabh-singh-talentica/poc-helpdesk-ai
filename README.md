# poc-helpdesk-ai

Spring Boot proof of concept for an AI-powered helpdesk. Customers raise tickets, support agents are assigned to them, and every change is recorded in an audit history.

## Documentation

- [Database Schema Design](docs/HelpDesk-AI-Database-Schema-Design.md): tables, ERD, indexes, ticket lifecycle, optimistic locking, Flyway migrations.

## Tech stack

Java 21, Spring Boot 4.2.1, Spring Data JPA (Hibernate), PostgreSQL 16 with pgvector, Flyway, MapStruct, Lombok, Log4j2, Maven.

## Prerequisites

| Tool | Version | Check |
|------|---------|-------|
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -version` |
| Docker Desktop (with Compose) | recent | `docker compose version` |
| Git | any | `git --version` |

## Setup

1. **Clone the repository**

   ```bash
   git clone <repository-url>
   cd poc-helpdesk-ai
   ```

2. **Start PostgreSQL (with pgvector)**

   ```bash
   docker compose up -d
   ```

   This starts container `helpdesk-postgres` (image `pgvector/pgvector:pg16`) with:

   | Setting | Value |
   |---------|-------|
   | Host / port | `localhost:5433` (mapped to 5432 in the container) |
   | Database | `helpdesk_db` |
   | User / password | `helpdesk` / `helpdesk123` |

   Check it is healthy: `docker compose ps` (status should show `healthy`).

3. **Database schema**

   Nothing to run manually. Flyway applies the migrations in `src/main/resources/db/migration` (`V1` to `V3`) automatically when the application starts. Hibernate only validates the schema (`ddl-auto: validate`).

4. **Create the test database (only needed to run tests)**

   Tests use a separate database, `helpdesk_test_db` (see `src/test/resources/application-test.yml`). Docker creates only `helpdesk_db`, so create the other one once:

   ```bash
   docker exec -it helpdesk-postgres psql -U helpdesk -d helpdesk_db -c "CREATE DATABASE helpdesk_test_db;"
   ```

## Start the application

```bash
# Windows
.\mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

The app listens on <http://localhost:8080>. On startup you should see Flyway applying `V1`, `V2`, `V3`, then Spring Boot's "Started PocHelpdeskAiApplication" message.

Logs are written to the console and to the `logs/` folder (`helpdesk.log`, and `helpdesk-error.log` for WARN and above). `logs/` is not committed.

### Run the tests

```bash
.\mvnw.cmd test        # Windows
./mvnw test            # macOS / Linux
```

### Build a jar

```bash
.\mvnw.cmd clean package
java -jar target/poc-helpdesk-ai-0.0.1-SNAPSHOT.jar
```

## Try the API

Base path: `/api/v1`

| Method | Endpoint | Purpose |
|--------|----------|---------|
| `POST` | `/auth/register` | Specify `CUSTOMER` (public) or `AGENT` (ADMIN only) |
| `GET` | `/agents?page=0&size=10` | List active agents (size 1 to 100) |
| `POST` | `/tickets` | Create a ticket |
| `GET` | `/tickets/{ticketId}` | Get a ticket by id |
| `PATCH` | `/tickets/{ticketId}/status` | Change status with the current version and mandatory remarks (AGENT or ADMIN) |
| `GET` | `/tickets/{ticketId}/history` | Read the ticket's events and remarks |

For example, to start work on an assigned, open ticket at version 1, send this JSON to `PATCH /api/v1/tickets/{ticketId}/status`.

```json
{
  "status": "IN_PROGRESS",
  "version": 1,
  "remarks": "I reproduced the login error and am checking the sign-in logs."
}
```

Missing or blank remarks return HTTP 400. Each status change saves its remarks in ticket history, visible to the customer. Repeating the current status creates no event and saves no additional remarks.

A ticket needs an existing customer, and there is no customer API or seed data yet, so insert one first:

```bash
docker exec -it helpdesk-postgres psql -U helpdesk -d helpdesk_db -c "INSERT INTO customers (full_name, email) VALUES ('Test Customer', 'customer@example.com') RETURNING id;"
```

Then create a ticket with the returned id:

```bash
curl -X POST http://localhost:8080/api/v1/tickets \
  -H "Content-Type: application/json" \
  -d '{"customerId":"<customer-id>","subject":"Cannot log in","description":"Login page shows an error."}'
```

Register an agent with an admin token. For public customer registration, set `"role":"CUSTOMER"` and omit the authorization header. Both roles require a password. Passwords assigned by an authenticated admin are temporary. The account owner must [change the password on first login](docs/register-user-api.md#first-login-with-a-temporary-password) and sign in again to access business APIs.

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Asha","lastName":"Rao","location":"Mumbai","email":"asha@example.com","password":"example-password","role":"AGENT"}'
```

- **Swagger UI:** <http://localhost:8080/swagger-ui.html>
- **OpenAPI JSON spec:** <http://localhost:8080/v3/api-docs>
- **Health check:** <http://localhost:8080/actuator/health>

## Agent skills

Project skills live in [`.agents/skills`](.agents/skills) and are discovered automatically by Antigravity.

| Skill | Purpose |
|-------|---------|
| [`git-commit-message`](.agents/skills/git-commit-message/SKILL.md) | Generates Conventional Commits messages from the actual diff. |
| [`jira-create-issue`](.agents/skills/jira-create-issue/SKILL.md) | Connects to the Atlassian (Jira) MCP server and creates issues. |

> No credentials are stored in this repo. Jira authentication is done through OAuth or your own environment variables
> (see `jira-create-issue/resources/mcp_config.example.json`).
