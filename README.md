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
| Docker Desktop (with Compose) | recent | `docker compose version` |
| Git | any | `git --version` |

Maven is not required; use the bundled wrapper (`mvnw` / `mvnw.cmd`).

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
| `POST` | `/agents` | Create a support agent |
| `GET` | `/agents?page=0&size=10` | List active agents (size 1 to 100) |
| `POST` | `/tickets` | Create a ticket |
| `GET` | `/tickets/{ticketId}` | Get a ticket by id |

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

Create an agent:

```bash
curl -X POST http://localhost:8080/api/v1/agents \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Asha Rao","email":"asha@example.com"}'
```

Health check: <http://localhost:8080/actuator/health>

## Troubleshooting

| Problem | Fix |
|---------|-----|
| `Connection refused` on startup | Database is not running. Run `docker compose up -d` and wait until healthy. |
| Port `5433` already in use | Stop the other service, or change the host port in `docker-compose.yml` and the URL in `application.yaml`. |
| `Schema-validation` error | Entities and schema differ. Do not edit applied migrations; add a new `V<n>__*.sql`. |
| Tests fail with `database "helpdesk_test_db" does not exist` | Run the step "Create the test database". |
| `error: release version 21 not supported` | Your JDK is older than 21. Install JDK 21 and check `JAVA_HOME`. |
| Reset the database completely | `docker compose down -v` then `docker compose up -d` (deletes all data). |

> The database password in this repo is for local development only. Do not reuse it elsewhere.
## Agent skills

Project skills live in [`.agents/skills`](.agents/skills) and are discovered automatically by Antigravity.

| Skill | Purpose |
|-------|---------|
| [`git-commit-message`](.agents/skills/git-commit-message/SKILL.md) | Generates Conventional Commits messages from the actual diff. |
| [`jira-create-issue`](.agents/skills/jira-create-issue/SKILL.md) | Connects to the Atlassian (Jira) MCP server and creates issues. |

> No credentials are stored in this repo. Jira authentication is done through OAuth or your own environment variables
> (see `jira-create-issue/resources/mcp_config.example.json`).
