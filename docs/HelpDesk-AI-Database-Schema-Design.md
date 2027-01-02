# HelpDesk AI database schema design

PostgreSQL stores accounts, profiles, tickets and ticket history. This document covers the schema through **Flyway V6**. The [SQL migrations](../src/main/resources/db/migration/) define the database constraints. The [JPA entities](../src/main/java/com/helpdesk/ai/entity/) and [services](../src/main/java/com/helpdesk/ai/service/impl/) implement additional business rules. Hibernate validates the schema at startup with `ddl-auto: validate`.

## Schema overview

The application owns six tables, each with a UUID primary key. Flyway tracks migrations separately in `flyway_schema_history`.

| Table | JPA entity | Responsibility |
|---|---|---|
| `users` | `AppUser` | Login identity, password hash, role and account state |
| `password_reset_tokens` | `PasswordResetToken` | Time-limited password reset requests |
| `customers` | `Customer` | Customer profiles and ticket ownership |
| `support_agents` | `SupportAgent` | Agent profiles and eligibility for assignment |
| `tickets` | `Ticket` | Current ticket state, assignee and optimistic lock version |
| `ticket_history` | `TicketHistory` | Events associated with each recorded ticket version |

## Entity relationship diagram (ERD)

Each box represents a table. Start with **one record** in a box and follow an arrow to see how many records it can connect to.

```mermaid
flowchart TD
    U["Login accounts<br/>(users)"]
    C["Customers<br/>(customers)"]
    A["Support agents<br/>(support_agents)"]
    R["Password reset tokens<br/>(password_reset_tokens)"]
    T["Tickets<br/>(tickets)"]
    H["History events<br/>(ticket_history)"]

    U -->|"can link to 0 or 1"| C
    U -->|"can link to 0 or 1"| A
    U -->|"can have 0 or more"| R
    C -->|"can raise 0 or more"| T
    A -->|"can handle 0 or more"| T
    T -->|"can have 0 or more"| H
    A -->|"can appear as the previous or new agent<br/>in 0 or more"| H
```

### How to read the customer and ticket relationship

Follow **Customers → Tickets**. One customer can raise many tickets, or none at all. Now read the same link backwards. Each ticket belongs to exactly one customer. These are two ways of describing the same relationship.

Imagine Priya reports two problems. Ticket T1 is assigned to Ravi and T2 is still unassigned.

| Start with one record | Ask | Answer | Relationship |
|---|---|---|---|
| Priya | How many tickets can she raise? | Zero, one or many. She has two here. | One-to-many |
| Ticket T1 | How many customers own it? | Exactly one, Priya. | Many-to-one |
| Ticket T2 | How many agents can be assigned to it at once? | Zero or one. It has none yet. | Many-to-one, with an optional agent |
| Priya's login account | How many customer profiles can it link to? | At most one. That profile can also link to at most one account. | Optional one-to-one |

You can see the link in the stored data. Both tickets contain the same customer ID, `C1`. This ID is a **foreign key**, a value that points to a record in another table. The examples use short IDs in place of UUIDs.

| Ticket | `tickets.customer_id` | `tickets.assigned_agent_id` |
|---|---|---|
| T1 | C1 (Priya) | A1 (Ravi) |
| T2 | C1 (Priya) | `NULL` (no agent yet) |

### Tickets, agents and history

**Reading back from a ticket**, each ticket has exactly one customer and at most one current agent. Each history event belongs to exactly one ticket through `ticket_history.ticket_id`.

**Why does the agent also connect to history?** Suppose Ravi hands T1 to Meera. The ticket now points to Meera, while the reassignment event remembers both agents.

| Question | Answer | Where the link is stored |
|---|---|---|
| Who handles T1 now? | Meera | `tickets.assigned_agent_id` |
| Who handled it before this change? | Ravi | `ticket_history.previous_agent_id` |
| Who received it in this change? | Meera | `ticket_history.new_agent_id` |

Each history event can reference at most one previous agent and one new agent. A creation event has neither. If T1 changes hands again, this earlier event still records Ravi and Meera.

### Login accounts, profiles and password resets

**Why are the counts different?** All three tables use `user_id` to point to `users.id`. The rules on that column determine how many links are possible.

- **Profiles.** In `customers` and `support_agents`, `user_id` is optional and unique within each table. A profile can exist without a login. Two customer profiles cannot share a login, and the same rule applies to two agent profiles.
- **Reset tokens.** In `password_reset_tokens`, `user_id` is required and can repeat. If Priya requests two password resets, both token records point to her account. Each token belongs to exactly one account.

### What happens when a record is deleted?

Deleting a user cascades to that user's reset tokens. Linked profiles must be unlinked or removed before the user can be deleted. The remaining foreign keys also prevent deleting referenced records, including agents referenced only by history.

## Accounts and profiles

The database allows one role per account from `CUSTOMER`, `READER`, `AGENT` and `ADMIN`. Registration creates an account and its matching profile in one transaction. Customers can self-register. Creating an agent requires an administrator. The registration service accepts only customer and agent roles.

The database checks each profile table independently. It allows one account to have both a customer profile and an agent profile, even though the account has only one role. It also allows accounts without profiles.

Email is unique separately in each of the three tables. Registration normalizes email and checks for existing addresses case-insensitively. [CurrentUserService](../src/main/java/com/helpdesk/ai/security/CurrentUserService.java) resolves customer ownership by authenticated email. Keeping account and profile email addresses aligned matters for ticket access. PostgreSQL does not enforce that alignment.

### Passwords and reset requests

The application stores BCrypt password hashes in `users`. Account enablement and the requirement to change a password are separate from an agent's `active` flag, which determines assignment eligibility.

A reset request stores a unique SHA-256 digest of the token with a 15-minute lifetime. The reset service rejects expired or used tokens. It saves the new password hash and marks the token used in the same transaction. A user can have multiple reset requests.

## Ticket lifecycle

Customers can create tickets only for themselves. The service resolves their profile and rejects a different customer ID. When the current user does not supply a customer through that lookup, the request must identify an existing customer.

```mermaid
stateDiagram-v2
    [*] --> OPEN
    OPEN --> IN_PROGRESS
    IN_PROGRESS --> RESOLVED
    RESOLVED --> IN_PROGRESS
    RESOLVED --> CLOSED
    CLOSED --> [*]
```

PostgreSQL checks the allowed status values. [TicketStatus](../src/main/java/com/helpdesk/ai/enums/TicketStatus.java) defines the transitions, and `Ticket` enforces assignment rules.

- Tickets start open and unassigned. Assignment alone leaves the status unchanged.
- Only open or in-progress tickets can be assigned or reassigned, and the target agent must be active.
- Entering `IN_PROGRESS` requires an assignee, including when reopening a resolved ticket.
- Closed tickets have no outgoing transitions.

## Transactions, concurrency and audit history

[TicketServiceImpl](../src/main/java/com/helpdesk/ai/service/impl/TicketServiceImpl.java) writes each ticket change and its history event in one transaction. Creation uses `saveAndFlush()`. Assignment and status changes flush the managed ticket before recording its updated version. A flush sends SQL to PostgreSQL while the transaction remains open. A failed history insert rolls back the ticket change too.

Hibernate uses `Ticket.version` (`@Version`) to detect competing writes after a ticket has been loaded. Client version checks cover a different interval, from the client's last read to the service's current read.

**Assignment concurrency gap.** Both update requests require a version. Status updates compare it with the loaded ticket version. Assignment currently ignores the submitted version, so a stale assignment can overwrite a change committed before the service loaded the ticket.

### Reading the audit trail

Every status update request requires nonblank `remarks`. The application trims surrounding whitespace and stores the explanation in `ticket_history.remarks` alongside the old and new status. Each transition keeps its own remarks. Anyone who can read the ticket history, including the customer, can see them.

Creation and assignment events do not require remarks. Older status changes can have null remarks. PostgreSQL enforces the check on new and updated rows using a `NOT VALID` constraint so the upgrade preserves existing history.

Creation records `CREATED`. The first assignment records `ASSIGNED`, and subsequent agent changes record `REASSIGNED`. A `STATUS_CHANGED` event captures the previous and new status. Repeating the current assignment or status produces no new event after applicable checks pass.

For example, a ticket created at version 0, assigned at version 1 and moved to `IN_PROGRESS` at version 2 has three events. The unique constraint `uk_history_ticket_version` permits at most one event per ticket version. It does not guarantee that every version has an event. V3 did not backfill creation events for existing tickets.

`GET /api/v1/tickets/{ticketId}/history` returns paginated events ordered by ascending ticket version. The application treats history as append-only. The schema has no trigger preventing edits or deletes and no field identifying the user who performed a change. Agent references identify assignees.

## Indexing strategy

PostgreSQL supplies indexes for primary keys and unique constraints, including profile links, email addresses and reset token digests. The unique index on `(ticket_id, ticket_version)` also supports ordered history reads for a single ticket.

| Explicit index | Access path |
|---|---|
| `idx_tickets_customer_id` | Tickets for a customer |
| `idx_tickets_assigned_agent` | Tickets assigned to an agent |
| `idx_tickets_created_at_id` | Newest tickets first, with descending ID as the tie-breaker |
| `idx_tickets_status_created_at` | Tickets within a status ordered by newest creation time |
| `idx_password_reset_tokens_user_id` | Reset requests belonging to a user, including cascading deletes |

The ticket indexes support these query patterns. The current `searchTickets` implementation still returns `null`, and `TicketSpecification` is empty.

## Redis and persistence boundaries

- **Ticket cache.** Ticket reads by ID cache a serialized `TicketResponse` in `ticketById`. Assignment and status updates evict the ticket entry. The [Redis cache manager](../src/main/java/com/helpdesk/ai/config/RedisCacheConfig.java) is transaction-aware, so cache changes follow a successful commit.
- **JWT revocation.** [TokenBlacklistService](../src/main/java/com/helpdesk/ai/security/TokenBlacklistService.java) stores revoked JWT identifiers in Redis until the tokens expire. If Redis cannot be queried, the service logs a warning and allows validation to continue. PostgreSQL has no revocation table.

## Migration history and upgrade considerations

| Version | Change |
|---|---|
| V1 | Enables the PostgreSQL `vector` extension. No application table uses a vector column yet. |
| V2 | Creates customers and tickets, including the ticket status check and customer index. |
| V3 | Adds support agents, assignment, optimistic locking, ticket history and ticket indexes. Backfills ticket `updated_at` from `created_at`. |
| V4 | Splits `full_name` into required first and last names on both profiles, adds optional location and removes legacy `keycloak_user_id` columns if present. |
| V5 | Creates accounts and password reset tokens, then adds optional unique account links to both profile tables. |
| V6 | Adds `ticket_history.remarks` and requires a nonblank value for new `STATUS_CHANGED` events. |

**Remarks migration.** All SQL sources live in `src/main/resources/db/migration`. Maven packages the [dated remarks script](../src/main/resources/db/migration/V1_02012027_1136__add_ticket_history_remarks.sql) one level higher under `db/` so Flyway does not discover a separate migration before V2. The [V6 Java migration](../src/main/java/db/migration/V6__add_ticket_history_remarks.java) runs it after V5 and supplies its checksum. Existing databases with V6 applied need no repair or manual SQL.

**V4 data conversion.** The migration splits a trimmed name at its first space and uses an empty last name for single-word names. Each new name field allows 60 characters. Check legacy names for longer components before upgrading, since the original full name allowed 100 characters.

**V5 startup linking.** V5 leaves existing profiles unlinked. On application startup, [UserAuthBootstrapRunner](../src/main/java/com/helpdesk/ai/config/UserAuthBootstrapRunner.java) creates the default administrator if missing, then links unlinked customers and agents by case-insensitive email. It reuses matching accounts or creates accounts requiring a password change. Newly created accounts for inactive agents start disabled. Review overlapping customer and agent emails because the runner can link both profiles to a single account with one role.

## Mapping discrepancy

V3 defines `ticket_history.event_type` as `VARCHAR(30)`, while `TicketHistory` declares a length of 25. All current event names fit both limits. Align the lengths before adding longer event names.
