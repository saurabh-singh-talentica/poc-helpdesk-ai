# 1. Project Overview

## 1.1 Purpose and business objectives

HelpDesk AI is a proof-of-concept help desk platform. Customers raise support tickets, support agents are assigned to them, tickets move through a controlled lifecycle, and every important change is recorded for audit. AI features are planned for later lessons.

| Objective | Status |
|---|---|
| Customers can raise tickets (subject and description) | Implemented (`POST /api/v1/tickets`) |
| Tickets can be read by id | Implemented (`GET /api/v1/tickets/{ticketId}`) |
| Support agents can be created and listed (active only) | Implemented (`POST` and `GET /api/v1/agents`) |
| Tickets can be assigned and reassigned to active agents | Implemented (`PATCH /api/v1/tickets/{ticketId}/assign`) |
| Ticket status lifecycle with validated transitions | Implemented (`PATCH /api/v1/tickets/{ticketId}/status`) |
| Immutable audit trail of ticket events | Implemented (`CREATED`, `ASSIGNED`, `REASSIGNED` and `STATUS_CHANGED` events are written) |
| Ticket history listing | Implemented (`GET /api/v1/tickets/{ticketId}/history`, paged and sorted by `ticketVersion` ascending) |
| Ticket search | Not implemented (`searchTickets` stub returns `null`; `TicketSpecification` is empty) |

## 1.2 Technology stack

| Layer | Technology |
|---|---|
| Language and runtime | Java 21 |
| Framework | Spring Boot 4.2.1 (web MVC, validation, actuator, Data JPA) |
| Persistence | Hibernate / JPA with `ddl-auto: validate` |
| Database | PostgreSQL 16 (`pgvector/pgvector:pg16` Docker image, port 5433, database `helpdesk_db`) |
| Migrations | Flyway (`spring-boot-starter-flyway`, `flyway-database-postgresql`) |
| Mapping | MapStruct 1.6.3 |
| Boilerplate reduction | Lombok |
| Logging | Log4j2 (via `spring-boot-starter-log4j2`) |
| API documentation | Springdoc OpenAPI 3 / Swagger UI (`springdoc-openapi-starter-webmvc-ui` 3.3.0; UI at `/swagger-ui.html`, spec at `/v3/api-docs`) |

## 1.3 Database design objectives

- **Integrity first:** primary keys, foreign keys, `NOT NULL`, `UNIQUE` and `CHECK` constraints enforce rules even if the application is bypassed.
- **Schema as code:** all DDL is versioned in Flyway; Hibernate only validates, it never alters the schema.
- **Safe concurrency:** optimistic locking with a `version` column prevents lost updates.
- **Auditability:** an append-only `ticket_history` table records who or what changed, from which value, to which value, and at which ticket version.
- **Query performance:** indexes match the known access paths (by customer, by agent, by status, by recency).
- **Extensibility:** UUID keys, `TIMESTAMPTZ` timestamps and the pgvector extension leave room for AI features.

\pagebreak

# 2. Database Schema Overview

Four business tables exist, plus Flyway's own bookkeeping table (`flyway_schema_history`, managed by Flyway and not part of the application model).

| Table | Purpose | Created in | Entity class |
|---|---|---|---|
| `customers` | People who raise tickets | V2 | `Customer` |
| `tickets` | Support requests and their current state | V2 (extended in V3) | `Ticket` |
| `support_agents` | Staff who work on tickets | V3 | `SupportAgent` |
| `ticket_history` | Append-only audit log of ticket events | V3 | `TicketHistory` |

Also created: PostgreSQL extension `vector` (pgvector) in V1. **No table uses a vector column yet.**

## 2.1 Entity classes and enums

| Java type (package `com.helpdesk.ai`) | Role |
|---|---|
| `entity.Customer`, `entity.SupportAgent`, `entity.Ticket`, `entity.TicketHistory` | JPA entities mapped one-to-one to the tables above |
| `enums.TicketStatus` | OPEN, IN_PROGRESS, RESOLVED, CLOSED; owns the transition rule `canTicketTransitionTo` |
| `enums.TicketEventType` | CREATED, ASSIGNED, REASSIGNED, STATUS_CHANGED |
| `enums.TicketSortBy` | CREATED_AT, SUBJECT, STATUS (used by the not-yet-implemented search) |
| `repository.*` | Spring Data repositories for each entity |
| `service.impl.TicketServiceImpl`, `SupportAgentServiceImpl` | Business logic and transaction boundaries |

All enums are stored as text (`@Enumerated(EnumType.STRING)`), so database values stay readable and reordering the enum cannot corrupt data.

# 3. Entity Relationship Diagram (ERD)

## 3.1 Relationships and cardinality

| Parent | Child | Cardinality | Foreign key | Optional? | JPA mapping |
|---|---|---|---|---|---|
| `customers` | `tickets` | 1 to 0..N | `tickets.customer_id` | Mandatory (NOT NULL) | `@ManyToOne(LAZY, optional=false)` |
| `support_agents` | `tickets` | 1 to 0..N | `tickets.assigned_agent_id` | Optional (unassigned tickets) | `@ManyToOne(LAZY)` |
| `tickets` | `ticket_history` | 1 to 1..N | `ticket_history.ticket_id` | Mandatory | Plain `UUID ticketId` field (no association) |
| `support_agents` | `ticket_history` | 1 to 0..N | `ticket_history.previous_agent_id` | Optional | Plain `UUID` field |
| `support_agents` | `ticket_history` | 1 to 0..N | `ticket_history.new_agent_id` | Optional | Plain `UUID` field |

## 3.2 Mermaid ERD code

```mermaid
erDiagram
    CUSTOMERS ||--o{ TICKETS : "1 customer to N tickets"
    SUPPORT_AGENTS |o--o{ TICKETS : "1 agent to N tickets"
    TICKETS ||--|{ TICKET_HISTORY : "1 ticket to N history rows"
    SUPPORT_AGENTS |o--o{ TICKET_HISTORY : "1 agent to N rows (previous_agent_id)"
    SUPPORT_AGENTS |o--o{ TICKET_HISTORY : "1 agent to N rows (new_agent_id)"

    CUSTOMERS {
        UUID id PK
        VARCHAR_100 full_name
        VARCHAR_255 email UK
    }
    SUPPORT_AGENTS {
        UUID id PK
        VARCHAR_100 full_name
        VARCHAR_255 email UK
        BOOLEAN active
    }
    TICKETS {
        UUID id PK
        UUID customer_id FK
        UUID assigned_agent_id FK
        VARCHAR_200 subject
        TEXT description
        VARCHAR_30 status
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        BIGINT version
    }
    TICKET_HISTORY {
        UUID id PK
        UUID ticket_id FK
        VARCHAR_30 event_type
        VARCHAR_30 previous_status
        VARCHAR_30 new_status
        UUID previous_agent_id FK
        UUID new_agent_id FK
        BIGINT ticket_version
        TIMESTAMPTZ occurred_at
    }
```

## 3.3 Relationships in plain English

| # | Relationship | In plain English | Type |
|---|---|---|---|
| 1 | `customers` to `tickets` | One customer can raise **many** tickets. Each ticket belongs to **one** customer. | One-to-many (1 : N) |
| 2 | `support_agents` to `tickets` | One agent can be assigned **many** tickets. Each ticket has **one** agent at a time, or none while unassigned. | One-to-many (1 : N) |
| 3 | `tickets` to `ticket_history` | One ticket has **many** history rows. Each history row belongs to **one** ticket. | One-to-many (1 : N) |
| 4 | `support_agents` to `ticket_history` (`previous_agent_id`) | One agent can appear as the previous agent in **many** history rows. Each history row has **one** previous agent, or none. | One-to-many (1 : N) |
| 5 | `support_agents` to `ticket_history` (`new_agent_id`) | One agent can appear as the new agent in **many** history rows. Each history row has **one** new agent, or none. | One-to-many (1 : N) |

Read the same relationships from the other direction:

- Many tickets belong to one customer (**many-to-one**, N : 1).
- Many tickets can have the same assigned agent (**many-to-one**, N : 1).
- Many history rows belong to one ticket (**many-to-one**, N : 1).

"One-to-many" and "many-to-one" describe the same relationship, just read from opposite ends. The foreign key column is always on the **"many" side** (for example `tickets.customer_id` points to `customers.id`).

This schema has **no many-to-many** relationship. A ticket has only one current agent; earlier agents are kept as a log in `ticket_history`.

\pagebreak

# 4. Detailed Table Design

## 4.1 `customers`

**Purpose:** stores the people who raise tickets. Created in V2.

| Column | Data type | Key | Nullable | Default | Constraints | Description |
|---|---|---|---|---|---|---|
| `id` | `UUID` | PK | No | `gen_random_uuid()` | Primary key | Unique customer identifier |
| `full_name` | `VARCHAR(100)` | | No | none | | Customer display name |
| `email` | `VARCHAR(255)` | | No | none | `UNIQUE` | Customer email; one customer per email |

## 4.2 `support_agents`

**Purpose:** stores staff who can be assigned to tickets. Created in V3.

| Column | Data type | Key | Nullable | Default | Constraints | Description |
|---|---|---|---|---|---|---|
| `id` | `UUID` | PK | No | none (generated by Hibernate) | Primary key | Unique agent identifier |
| `full_name` | `VARCHAR(100)` | | No | none | | Agent display name (trimmed by the entity) |
| `email` | `VARCHAR(255)` | | No | none | `UNIQUE` | Agent email (lower-cased and trimmed by the entity) |
| `active` | `BOOLEAN` | | No | `TRUE` | | Only active agents can receive tickets |

## 4.3 `tickets`

**Purpose:** the central table. Holds the current state of each support request. Created in V2; V3 added `assigned_agent_id`, `updated_at` and `version`.

| Column | Data type | Key | Nullable | Default | Constraints | Description |
|---|---|---|---|---|---|---|
| `id` | `UUID` | PK | No | `gen_random_uuid()` | Primary key | Unique ticket identifier |
| `customer_id` | `UUID` | FK to `customers(id)` | No | none | `fk_tickets_customer` | Customer who raised the ticket |
| `subject` | `VARCHAR(200)` | | No | none | | Short title (trimmed by the entity) |
| `description` | `TEXT` | | No | none | | Full problem description (trimmed by the entity) |
| `status` | `VARCHAR(30)` | | No | none (set to OPEN by the entity) | `chk_ticket_status`: OPEN, IN_PROGRESS, RESOLVED, CLOSED | Current lifecycle state |
| `created_at` | `TIMESTAMPTZ` | | No | `CURRENT_TIMESTAMP` | Not updatable in JPA | Creation time (UTC instant) |
| `assigned_agent_id` | `UUID` | FK to `support_agents(id)` | **Yes** | NULL | `fk_tickets_assigned_agent` | Current owner; NULL means unassigned |
| `updated_at` | `TIMESTAMPTZ` | | No | none | Added nullable, back-filled with `created_at`, then set `NOT NULL` | Last modification time |
| `version` | `BIGINT` | | No | `0` | `@Version` in JPA | Optimistic-lock counter, see Section 7 |

## 4.4 `ticket_history`

**Purpose:** append-only audit trail. One row per ticket event. Created in V3. All entity columns are `updatable = false`, so rows are never modified after insert.

| Column | Data type | Key | Nullable | Default | Constraints | Description |
|---|---|---|---|---|---|---|
| `id` | `UUID` | PK | No | none (generated by Hibernate) | Primary key | Unique audit record identifier |
| `ticket_id` | `UUID` | FK to `tickets(id)` | No | none | `fk_history_ticket` | Ticket this event belongs to |
| `event_type` | `VARCHAR(30)` | | No | none | `chk_history_event_type`: CREATED, ASSIGNED, REASSIGNED, STATUS_CHANGED | What happened |
| `previous_status` | `VARCHAR(30)` | | Yes | NULL | | Status before the change (STATUS_CHANGED only) |
| `new_status` | `VARCHAR(30)` | | Yes | NULL | | Status after the change (CREATED and STATUS_CHANGED) |
| `previous_agent_id` | `UUID` | FK to `support_agents(id)` | Yes | NULL | `fk_history_previous_agent` | Agent before the change (REASSIGNED) |
| `new_agent_id` | `UUID` | FK to `support_agents(id)` | Yes | NULL | `fk_history_new_agent` | Agent after the change (ASSIGNED, REASSIGNED) |
| `ticket_version` | `BIGINT` | | No | none | Part of `uk_history_ticket_version` | Ticket `version` at the time of the event |
| `occurred_at` | `TIMESTAMPTZ` | | No | none | | When the event was recorded (set by the application) |

Table-level constraint: `uk_history_ticket_version UNIQUE (ticket_id, ticket_version)`.

## 4.5 Which columns are filled for each event type

| `event_type` | `previous_status` | `new_status` | `previous_agent_id` | `new_agent_id` |
|---|---|---|---|---|
| CREATED | NULL | status (OPEN) | NULL | NULL |
| ASSIGNED | NULL | NULL | NULL | agent |
| REASSIGNED | NULL | NULL | old agent | new agent |
| STATUS_CHANGED | old status | new status | NULL | NULL |

> **Inconsistency 1 (column length):** the migration defines `ticket_history.event_type` as `VARCHAR(30)`, but the entity declares `length = 25`. This does not fail validation (Hibernate does not compare lengths) and all current values fit, but the two should match.

> **Inconsistency 2 (ID defaults):** `customers.id` and `tickets.id` have `DEFAULT gen_random_uuid()`, but `support_agents.id` and `ticket_history.id` have no database default. They rely on Hibernate (`GenerationType.UUID`). Inserting through plain SQL would fail for these two tables unless an id is supplied.

\pagebreak

# 5. Database Indexing Strategy

## 5.1 Existing indexes

| Index | Table and columns | Origin | How it is created |
|---|---|---|---|
| `customers_pkey` | `customers(id)` | V2 | Implicit from PRIMARY KEY |
| `customers_email_key` | `customers(email)` | V2 | Implicit from UNIQUE |
| `tickets_pkey` | `tickets(id)` | V2 | Implicit from PRIMARY KEY |
| `idx_tickets_customer_id` | `tickets(customer_id)` | V2 | Explicit |
| `support_agents_pkey` | `support_agents(id)` | V3 | Implicit from PRIMARY KEY |
| `support_agents_email_key` | `support_agents(email)` | V3 | Implicit from UNIQUE |
| `ticket_history_pkey` | `ticket_history(id)` | V3 | Implicit from PRIMARY KEY |
| `uk_history_ticket_version` | `ticket_history(ticket_id, ticket_version)` | V3 | Implicit from UNIQUE constraint |
| `idx_tickets_assigned_agent` | `tickets(assigned_agent_id)` | V3 | Explicit |
| `idx_tickets_created_at_id` | `tickets(created_at DESC, id DESC)` | V3 | Explicit |
| `idx_tickets_status_created_at` | `tickets(status, created_at DESC)` | V3 | Explicit |

> NOTE: PostgreSQL does not auto-index foreign key columns. The implicit index names above are PostgreSQL defaults and may differ slightly by version.

## 5.2 Purpose and benefit of each explicit index

| Index | Query it serves | Performance benefit |
|---|---|---|
| `idx_tickets_customer_id` | "All tickets of a customer"; also speeds FK checks when deleting or updating a customer | Avoids a full table scan; lookup cost grows with the customer's tickets, not the whole table |
| `idx_tickets_assigned_agent` | "Tickets assigned to an agent" (`TicketFilter.agentId`); FK checks on `support_agents` | Fast agent workload queries |
| `idx_tickets_created_at_id` | Newest-first listing with stable paging (`ORDER BY created_at DESC, id DESC`) | Rows come out already sorted, and the `id` tiebreaker keeps page boundaries deterministic |
| `idx_tickets_status_created_at` | "Open tickets, newest first" (`WHERE status = ? ORDER BY created_at DESC`) | One index scan both filters and sorts; no separate sort step |
| `uk_history_ticket_version` | Audit lookups by ticket (leading column `ticket_id`) and duplicate-version protection | Doubles as the lookup index for "history of ticket X" |

## 5.3 Observations

- Indexes are defined only for access paths that exist or are clearly planned (`TicketFilter` has status, customer, agent). Sorting by `subject` (`TicketSortBy.SUBJECT`) has no supporting index.
- `ticket_history.previous_agent_id` and `new_agent_id` are foreign keys without an index. This is acceptable at proof-of-concept scale; it only matters if agents are deleted or "history by agent" queries are added.
- `keyword` search in `TicketFilter` is not implemented, so no text-search index exists.

# 6. Ticket Lifecycle Management

## 6.1 Ticket creation (Implemented)

`TicketServiceImpl.createTicket` runs in one transaction:

1. Load the customer; if missing, throw `ResourceNotFoundException` (HTTP 404).
2. Build `new Ticket(customer, subject, description)`: text is trimmed, `status = OPEN`, `createdAt = updatedAt = now`, `assignedAgent = null`.
3. `saveAndFlush` the ticket so it is written to the database immediately (`version` starts at 0).
4. Save a `CREATED` history row with `new_status = OPEN` and `ticket_version = 0`.

## 6.2 Agent assignment and reassignment (Implemented)

`TicketServiceImpl.assignTicket` applies these rules in order:

| Order | Rule | Where enforced | Failure |
|---|---|---|---|
| 1 | Agent must exist | Service | `ResourceNotFoundException` |
| 2 | Agent must be active | Service | `BadRequestException` |
| 3 | Ticket must exist | Service | `ResourceNotFoundException` |
| 4 | Assigning the agent who already owns the ticket is a no-op (no change, no history row) | Service | none |
| 5 | Ticket status must be OPEN or IN_PROGRESS | `Ticket.assignTo` | `ConflictException` |
| 6 | Agent must be active (second check) | `Ticket.assignTo` | `ConflictException` |

On success the entity sets `assignedAgent` and `updatedAt`, the service flushes (which increments `version`), then writes a history row: `ASSIGNED` if there was no previous agent, otherwise `REASSIGNED`. Assignment does **not** change the status.

> NOTE: Exposed via `PATCH /api/v1/tickets/{ticketId}/assign` (`TicketController.assignTicket`).

## 6.3 Status transitions (Implemented)

Exposed via `PATCH /api/v1/tickets/{ticketId}/status` (`TicketController.updateTicketStatus` -> `TicketServiceImpl.updateTicketStatus`). `PATCH` is used because only the ticket status is modified rather than replacing the full ticket resource.

Request body (`UpdateTicketStatusRequest`): `status` (required) and `version` (required, `>= 0`).

Execution flow in `TicketServiceImpl.updateTicketStatus` (`@Transactional`, `@CacheEvict`):

1. Load the ticket; if missing, throw `ResourceNotFoundException` (HTTP 404).
2. Compare `request.version()` with `ticket.getVersion()`; if they differ, throw `ConflictException` (HTTP 409).
3. If `request.status()` equals the current status, return the current `TicketResponse` without modifying the ticket or writing a history row.
4. Call `ticket.changeStatus(request.status())` to validate and apply the transition.
5. Call `ticketRepository.flush()` so Hibernate increments `version` immediately.
6. Save a `STATUS_CHANGED` row via `TicketHistory.statusChanged(ticket, previousStatus, request.status())`.
7. Evict the ticket from Redis cache (`ticketById`) after the transaction commits and return HTTP 200 with the updated `TicketResponse`.

Rules in `TicketStatus.canTicketTransitionTo` and `Ticket.changeStatus`:

| From | Allowed targets |
|---|---|
| OPEN | IN_PROGRESS |
| IN_PROGRESS | RESOLVED |
| RESOLVED | CLOSED, IN_PROGRESS (re-open) |
| CLOSED | none (terminal) |

Additional rules in `Ticket.changeStatus`:

- Changing to the same status is silently ignored (no update, no timestamp change).
- An invalid transition throws `ConflictException`.
- A ticket cannot move to IN_PROGRESS unless it has an assigned agent.
- A successful change updates `updatedAt`.

## 6.4 Ticket lifecycle diagram

```mermaid
stateDiagram-v2
    [*] --> OPEN : createTicket (history: CREATED)
    OPEN --> IN_PROGRESS : requires assigned agent
    IN_PROGRESS --> RESOLVED
    RESOLVED --> CLOSED
    RESOLVED --> IN_PROGRESS : re-open (requires assigned agent)
    CLOSED --> [*]
    note right of OPEN : assign / reassign allowed
    note right of IN_PROGRESS : assign / reassign allowed
```

Assignment is allowed only while the ticket is OPEN or IN_PROGRESS. RESOLVED and CLOSED tickets cannot be (re)assigned.

\pagebreak

# 7. Optimistic Locking and Concurrency Management

## 7.1 Purpose of `@Version`

`Ticket.version` (`BIGINT NOT NULL DEFAULT 0`, annotated `@Version`) detects two users changing the same ticket at the same time, so the second writer cannot silently overwrite the first (the *lost update* problem). It is called *optimistic* because no database lock is held while the user thinks; conflicts are detected only at write time.

## 7.2 Version increment mechanism

- A new ticket starts at version `0`.
- Every time Hibernate flushes an UPDATE to a modified `tickets` row, it increments the version automatically. The application never sets it.
- The UPDATE carries the version check:

```sql
UPDATE tickets
   SET assigned_agent_id = ?, updated_at = ?, version = 1
 WHERE id = ? AND version = 0;
```

## 7.3 How concurrent updates are prevented

If another transaction already changed the row, `version` in the database no longer matches, so the `WHERE` clause matches **0 rows**. Hibernate detects this and throws `ObjectOptimisticLockingFailureException`; the losing transaction is rolled back.

| Step | Transaction A | Transaction B | Ticket version in DB |
|---|---|---|---|
| 1 | Reads ticket (version 0) | Reads ticket (version 0) | 0 |
| 2 | Assigns agent X, flush: `UPDATE ... WHERE version = 0` succeeds | | 1 |
| 3 | | Assigns agent Y, flush: `UPDATE ... WHERE version = 0` matches 0 rows | 1 |
| 4 | Commits | Optimistic lock exception, rolled back | 1 (agent X) |

## 7.4 Role of `flush()` and `saveAndFlush()`

JPA does not run SQL at the moment of `save()`; it queues changes in the persistence context and sends them at flush time (before commit or before certain queries). The code flushes deliberately:

| Location | Call | Why |
|---|---|---|
| `createTicket` | `ticketRepository.saveAndFlush(ticket)` | Forces the INSERT now, so database errors (for example a foreign key failure) surface immediately and the audit row is written only for a ticket that really exists in the database |
| `assignTicket` | `ticketRepository.flush()` after `ticket.assignTo(agent)` | Forces the UPDATE now, so Hibernate increments `version` and any optimistic-lock conflict is raised **before** the history row is built. `TicketHistory` copies `ticket.getVersion()`, so it must be read after the flush to record the new version |
| `updateTicketStatus` | `ticketRepository.flush()` after `ticket.changeStatus(request.status())` | Forces the UPDATE now so Hibernate increments `version` before `TicketHistory.statusChanged(...)` records the new version |

Practical example: if the history row were created before the flush, it would store version `0` for an assignment that produces version `1`, and the `(ticket_id, ticket_version)` unique key would collide with the CREATED row.

> **Inconsistency 4 (client version check in `assignTicket`):** `updateTicketStatus` validates `request.version()` against `ticket.getVersion()` and throws `ConflictException` on mismatch. `AssignTicketRequest` also requires a `version` field, but `assignTicket` does not compare it yet. Compare `assignTicketRequest.version()` with `ticket.getVersion()` so assignment has the same stale-client protection.

# 8. Ticket History and Audit Design

## 8.1 Audit event types

| Event | Meaning | Written today? |
|---|---|---|
| `CREATED` | Ticket was created | Yes (`createTicket`) |
| `ASSIGNED` | First agent assignment (previous agent is NULL) | Yes (`assignTicket`) |
| `REASSIGNED` | Owner changed from one agent to another | Yes (`assignTicket`) |
| `STATUS_CHANGED` | Status moved to a new value | Yes (`updateTicketStatus`) |

## 8.2 Previous and new values

Each row stores the *before* and *after* of only the attribute that changed: statuses for status events, agent ids for assignment events. Unrelated columns are NULL (see Section 4.5). This keeps rows small and unambiguous.

## 8.3 Ticket version tracking

`ticket_version` copies `tickets.version` at the moment of the event. It gives each audit row a position in the ticket's timeline that does not depend on clocks.

## 8.4 Unique constraint

`UNIQUE (ticket_id, ticket_version)` guarantees that:

- one ticket version produces at most one audit row;
- a duplicated or replayed write fails instead of creating a second entry;
- audit rows for a ticket sort reliably by `ticket_version`.

> NOTE: The constraint only works if every history-writing event also bumps the ticket version. Status changes will do so through `changeStatus`. The no-op "same agent" assignment writes no row, which is consistent.

## 8.5 Reading ticket history (`GET /api/v1/tickets/{ticketId}/history`)

Exposed via `TicketController.getTicketHistory(ticketId, page, size)` with default query parameters `page = 0` and `size = 10`.

Execution flow in `TicketServiceImpl.getTicketHistory` (`@Transactional(readOnly = true)`):

1. Check `ticketRepository.existsById(ticketId)`; if missing, throw `ResourceNotFoundException` (HTTP 404) so an unknown ticket does not return a misleading empty page.
2. Build a validated `Pageable` via `PaginationUtils.create(page, size, Sort.by("ticketVersion").ascending())` (throws `BadRequestException` if `page < 0` or `size` is outside 1–100).
3. Query `TicketHistoryRepository.findAllByTicketId(ticketId, pageable)`, map each row with `TicketHistoryMapper`, and return `PageResponse<TicketHistoryResponse>` with HTTP 200.

## 8.6 Sample audit records for a full ticket lifecycle

Illustrative data (UUIDs shortened) showing all four event types across a complete ticket lifecycle:

| ticket_version | event_type | previous_status | new_status | previous_agent_id | new_agent_id | Business action |
|---|---|---|---|---|---|---|
| 0 | CREATED | NULL | OPEN | NULL | NULL | Customer raises the ticket |
| 1 | ASSIGNED | NULL | NULL | NULL | agent-A | Ticket assigned to agent A |
| 2 | REASSIGNED | NULL | NULL | agent-A | agent-B | Ticket handed to agent B |
| 3 | STATUS_CHANGED | OPEN | IN_PROGRESS | NULL | NULL | Agent B starts work |
| 4 | STATUS_CHANGED | IN_PROGRESS | RESOLVED | NULL | NULL | Fix delivered |
| 5 | STATUS_CHANGED | RESOLVED | IN_PROGRESS | NULL | NULL | Customer reports it is not fixed (re-open) |
| 6 | STATUS_CHANGED | IN_PROGRESS | RESOLVED | NULL | NULL | Fixed again |
| 7 | STATUS_CHANGED | RESOLVED | CLOSED | NULL | NULL | Ticket closed (terminal) |

Query to read the timeline:

```sql
SELECT ticket_version, event_type, previous_status, new_status,
       previous_agent_id, new_agent_id, occurred_at
  FROM ticket_history
 WHERE ticket_id = :ticketId
 ORDER BY ticket_version;
```

\pagebreak

# 9. Flyway Database Migration Strategy

## 9.1 Conventions

- Location: `src/main/resources/db/migration`.
- File name pattern: `V<version>__<description>.sql` (two underscores, lower-case words separated by underscores).
- Versions are strictly increasing integers; applied scripts are checksummed and **must never be edited** once applied. Fixes go into a new version.
- `spring.flyway.enabled: true`, and `spring.jpa.hibernate.ddl-auto: validate`, so Hibernate checks that entities match the schema at startup and fails fast on drift.

## 9.2 Execution order

| Order | Script | Purpose |
|---|---|---|
| 1 | `V1__enable_pgvector.sql` | Enable the pgvector extension |
| 2 | `V2__create_core_tables.sql` | `customers`, `tickets`, status check, customer index |
| 3 | `V3__add_ticket_management.sql` | `support_agents`, ticket assignment, versioning, `ticket_history`, indexes |

## 9.3 V1: enable pgvector

@@SQL V1__enable_pgvector.sql

## 9.4 V2: core tables

@@SQL V2__create_core_tables.sql

## 9.5 V3: ticket management

@@SQL V3__add_ticket_management.sql

Migration notes on V3: new columns are added to a populated table safely. `updated_at` is added nullable, back-filled with `UPDATE tickets SET updated_at = created_at`, then tightened to `NOT NULL`. `version` can be added `NOT NULL` at once because it has a default of `0`.

## 9.6 Support agent master data

**No master data or seed script exists.** None of V1, V2 or V3 inserts rows. Support agents are created at runtime through `POST /api/v1/agents`, and **customers have no creation endpoint or seed script**, so a customer row must currently be inserted manually before a ticket can be created.

> **Inconsistency 6:** because `createTicket` requires an existing customer and nothing creates customers, a fresh database cannot be used end to end without manual SQL. **Future recommendation:** add either a `V4__seed_*.sql` migration for reference data or a customer-creation API.

# 10. Data Integrity and Transaction Management

## 10.1 Referential integrity

| Rule | Enforced by |
|---|---|
| A ticket must belong to an existing customer | `fk_tickets_customer` + `NOT NULL` |
| An assigned agent must exist | `fk_tickets_assigned_agent` |
| A history row must reference an existing ticket | `fk_history_ticket` |
| History agent ids must be real agents | `fk_history_previous_agent`, `fk_history_new_agent` |
| Status values are restricted | `chk_ticket_status` |
| Event types are restricted | `chk_history_event_type` |

No foreign key declares `ON DELETE CASCADE`, so deleting a referenced customer, ticket or agent is blocked while dependent rows exist. This protects audit data. There are no delete endpoints today.

## 10.2 Transaction boundaries

| Method | Transaction | Notes |
|---|---|---|
| `createTicket` | `@Transactional` | Ticket insert and history insert commit or roll back together |
| `getTicketById` | `@Transactional(readOnly = true)` | Read-only hint (cached via `@Cacheable`) |
| `assignTicket` | `@Transactional` | Ticket assignment and history insert commit or roll back together; evicts cache on commit |
| `updateTicketStatus` | `@Transactional` | Ticket status update and `STATUS_CHANGED` history insert commit or roll back together; evicts cache on commit |
| `getTicketHistory` | `@Transactional(readOnly = true)` | Verifies ticket existence and reads paged history |
| `createAgent` | None declared (each repository call has its own transaction) | Single insert, so acceptable |
| `getActiveAgents` | None declared | Read only |

## 10.3 Rollback mechanism

`ResourceNotFoundException`, `BadRequestException` and `ConflictException` all extend `RuntimeException`, so Spring rolls back a `@Transactional` method when any of them escapes. In `createTicket`, if the history insert fails, the ticket insert is rolled back too, so a ticket can never exist without its CREATED audit row.

## 10.4 Duplicate prevention

| Duplicate | Application check | Database guarantee |
|---|---|---|
| Customer email | none | `UNIQUE (email)` |
| Agent email | `findByEmail` then `ConflictException` | `UNIQUE (email)` |
| Two audit rows for one ticket version | none | `UNIQUE (ticket_id, ticket_version)` |
| Concurrent edits of one ticket | none | `@Version` check |
| Re-assigning the same agent | Service no-op | none needed |

> **Inconsistency 8 (email case):** `SupportAgent` lower-cases the email before saving, but `createAgent` looks up `findByEmail` with the email exactly as sent. `Bob@x.com` therefore passes the check if `bob@x.com` exists, then is lower-cased and hits the database unique constraint, which raises an unhandled `DataIntegrityViolationException` (HTTP 500). Normalise the email before the lookup. The same applies to a race between two simultaneous requests. `customers.email` is not normalised at all.

## 10.5 Database-level and application-level validation

| Concern | Request validation (Bean Validation) | Domain rules (entity and service) | Database |
|---|---|---|---|
| Ticket subject | `@NotBlank`, max 200 | trimmed | `NOT NULL`, `VARCHAR(200)` |
| Ticket description | `@NotBlank`, max 5000 | trimmed | `NOT NULL`, `TEXT` |
| Customer reference | `@NotNull` | customer must exist | FK, `NOT NULL` |
| Agent name and email | `@NotBlank`, `@Size`, `@Email` | trimmed, lower-cased | `NOT NULL`, `UNIQUE` |
| Status | enum type | transition rules | `CHECK` list of values |
| Assignment | `agentId` `@NotNull` | active agent, OPEN/IN_PROGRESS only | FK |
| Pagination | none | page at least 0, size 1 to 100 (`PaginationUtils`) | none |

Note the database enforces **which values are legal** but not **which transitions are legal**; transitions exist only in application code.

# 11. Design Principles and Best Practices

## 11.1 SOLID

| Principle | Where it appears |
|---|---|
| Single Responsibility | `TicketHistory` only models audit events; `PaginationUtils` only builds validated pageables; controllers only handle HTTP |
| Open/Closed | New event types or statuses are added to enums and the `CHECK` constraints without changing the callers' structure |
| Liskov Substitution | Controllers depend on the `TicketService` and `SupportAgentService` contracts; any implementation can replace `*ServiceImpl` |
| Interface Segregation | Separate small service interfaces for tickets and agents |
| Dependency Inversion | Controllers depend on service interfaces; constructor injection via `@RequiredArgsConstructor` |

## 11.2 Object-oriented principles

| Principle | Example |
|---|---|
| Encapsulation | `Ticket` changes state only through `assignTo` and `changeStatus`; `SupportAgent` has no setters; `TicketHistory` has a private constructor and static factories |
| Abstraction | Service interfaces hide business logic from controllers |
| Polymorphism | Any `TicketService` implementation satisfies the same contract |
| Rich domain model | Business rules live in `Ticket` and `TicketStatus`, not in the service |

## 11.3 Separation of concerns and layering

`controller` (HTTP) to `service` (use cases and transactions) to `repository` (data access) to `entity` (domain and mapping). DTO records and MapStruct mappers keep API contracts apart from entities.

## 11.4 Database normalization

The schema is in **third normal form**: each fact is stored once. Customer and agent details are stored only in their own tables and referenced by id. Ticket history stores ids and enum values rather than copies of names. `ticket_history` intentionally repeats status and agent values over time, which is the purpose of an audit log and not a normalization defect.

## 11.5 Design patterns

| Pattern | Where | Benefit |
|---|---|---|
| Repository | Spring Data repositories | Removes SQL boilerplate; swappable persistence |
| DTO | `dto.request`, `dto.response` records | Entities are not exposed to clients |
| Mapper | MapStruct `TicketMapper` and others | Compile-time, type-safe mapping |
| Static factory method | `TicketHistory.created / assignmentChanged / statusChanged` | Named, intention-revealing construction; guarantees correct field combinations |
| State machine (enum-based) | `TicketStatus.canTicketTransitionTo` | One central place for transition rules |
| Optimistic locking | `@Version` on `Ticket` | Concurrency safety without database locks |
| Append-only audit log | `ticket_history` (`updatable = false`) | Trustworthy history |
| Dependency injection | Constructor injection | Easy testing and loose coupling |
| Global exception handling | `@RestControllerAdvice` | Consistent error responses |

# 12. Future Schema Extension (Future recommendations only)

> WARNING: Nothing in this section is implemented. It explains how the **existing** schema can grow, without adding tables or columns now.

| Upcoming capability | How the current schema supports it | Suggested direction (not implemented) |
|---|---|---|
| AI auto-triage | `tickets.subject` and `description` are the input text; `status`, `assigned_agent_id` and the history table record the outcome of routing | A new migration could add triage output columns (for example category and priority) or a separate table linked by `ticket_id`; AI-initiated changes could be distinguished in `ticket_history` by a new event type, which requires updating `chk_history_event_type` |
| Knowledge-base management | UUID keys and the migration pipeline allow independent new tables | New tables (articles and chunks) in a V4+ migration, independent of existing tables |
| pgvector | The `vector` extension is **already enabled** (V1) and the database image is `pgvector/pgvector:pg16` | Add `vector(n)` columns plus an ANN index (HNSW or IVFFlat) in a future migration; the embedding dimension depends on the chosen model |
| RAG | Ticket text can be retrieved as context; `ticket_history` provides resolution context | Retrieval would query chunk embeddings, then join back to tickets by id; keep embeddings in separate tables so the transactional tables stay narrow |

General guidance: add new capabilities as new Flyway versions, never edit V1 to V3, keep `ddl-auto: validate`, and avoid widening `tickets` with large or rarely read columns.

# 13. Summary of Inconsistencies Found

No changes were made to the code or schema. These are observations for review.

| # | Area | Finding | Risk | Suggested action |
|---|---|---|---|---|
| 1 | Schema vs entity | `ticket_history.event_type` is `VARCHAR(30)`; entity says `length = 25` | Low | Align the entity length |
| 2 | Schema | No DB default for `support_agents.id` and `ticket_history.id` | Low | Add `DEFAULT gen_random_uuid()` in a new migration, or document the Hibernate-only contract |
| 3 | Feature gap | `searchTickets` is a stub returning `null` and `TicketSpecification` is empty (`updateTicketStatus` and `getTicketHistory` are now implemented) | Medium | Implement search before documenting as available |
| 4 | Concurrency | Client-supplied `version` is enforced in `updateTicketStatus`, but still not compared in `assignTicket` | Medium | Compare `assignTicketRequest.version()` with `ticket.getVersion()` |
| 5 | Error handling | `ConflictException`, optimistic-lock and data-integrity violations now map to 409; `BadRequestException` still needs verification/mapping if unhandled | Low | Confirm `BadRequestException` returns 400 |
| 6 | Data setup | No seed or customer-creation path; no agent master data | Medium | Add seed migration or API |
| 7 | Duplicates | Agent email lookup is not normalised before the uniqueness check; customer email never normalised | Medium | Normalise before lookup |
| 8 | Configuration | Database credentials are stored in plain text in `application.yaml` and `docker-compose.yml` | Medium | Use environment variables or a secret store |
| 9 | Schema scope | pgvector is enabled but unused | Info | Expected; reserved for later lessons |
