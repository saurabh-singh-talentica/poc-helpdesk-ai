CREATE TABLE support_agents (
    id UUID PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

ALTER TABLE tickets
    ADD COLUMN assigned_agent_id UUID,
    ADD COLUMN updated_at TIMESTAMPTZ,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE tickets SET updated_at = created_at;

ALTER TABLE tickets
    ALTER COLUMN updated_at SET NOT NULL;

ALTER TABLE tickets
    ADD CONSTRAINT fk_tickets_assigned_agent
    FOREIGN KEY (assigned_agent_id)
    REFERENCES support_agents(id);

CREATE TABLE ticket_history (
    id UUID PRIMARY KEY,
    ticket_id UUID NOT NULL,
    event_type VARCHAR(30) NOT NULL,
    previous_status VARCHAR(30),
    new_status VARCHAR(30),

    previous_agent_id UUID,
    new_agent_id UUID,

    ticket_version BIGINT NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,

    CONSTRAINT fk_history_ticket
    FOREIGN KEY (ticket_id) REFERENCES tickets(id),

    CONSTRAINT fk_history_previous_agent
    FOREIGN KEY (previous_agent_id)
    REFERENCES support_agents(id),

    CONSTRAINT fk_history_new_agent
    FOREIGN KEY (new_agent_id)
    REFERENCES support_agents(id),

    CONSTRAINT chk_history_event_type
    CHECK (event_type IN (
            'CREATED',
            'ASSIGNED',
            'REASSIGNED',
            'STATUS_CHANGED'
            )),

    CONSTRAINT uk_history_ticket_version
    UNIQUE (ticket_id, ticket_version)
);

CREATE INDEX idx_tickets_assigned_agent
    ON tickets(assigned_agent_id);

CREATE INDEX idx_tickets_created_at_id
    ON tickets(created_at DESC, id DESC);

CREATE INDEX idx_tickets_status_created_at
    ON tickets(status, created_at DESC);