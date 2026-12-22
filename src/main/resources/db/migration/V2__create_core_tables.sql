CREATE TABLE customers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE
);

CREATE TABLE tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id UUID NOT NULL,
    subject VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tickets_customer
    FOREIGN KEY (customer_id)
    REFERENCES customers(id),

    CONSTRAINT chk_ticket_status
    CHECK (status IN (
        'OPEN',
        'IN_PROGRESS',
        'RESOLVED',
        'CLOSED'
    ))
);

CREATE INDEX idx_tickets_customer_id
    ON tickets(customer_id);