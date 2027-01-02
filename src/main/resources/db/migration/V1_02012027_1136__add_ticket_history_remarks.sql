-- NOT VALID preserves history recorded before remarks were collected.
-- PostgreSQL still checks every new or updated row.
ALTER TABLE ticket_history
    ADD COLUMN remarks TEXT,
    ADD CONSTRAINT chk_status_change_remarks
        CHECK (event_type <> 'STATUS_CHANGED'
               OR (remarks IS NOT NULL AND remarks ~ '[^[:space:]]')) NOT VALID;
