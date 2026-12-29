-- Idempotent V4 migration:
-- Ensures first_name, last_name, and location exist on customers and support_agents,
-- migrates data from full_name if it still exists, and drops any leftover keycloak_user_id column.

ALTER TABLE customers
    ADD COLUMN IF NOT EXISTS first_name VARCHAR(60),
    ADD COLUMN IF NOT EXISTS last_name VARCHAR(60),
    ADD COLUMN IF NOT EXISTS location VARCHAR(150);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'customers'
          AND column_name = 'full_name'
    ) THEN
        UPDATE customers
        SET first_name = COALESCE(first_name, split_part(btrim(full_name), ' ', 1)),
            last_name  = COALESCE(last_name, CASE
                             WHEN position(' ' IN btrim(full_name)) > 0
                                 THEN btrim(substring(btrim(full_name) FROM position(' ' IN btrim(full_name)) + 1))
                             ELSE ''
                         END);
        ALTER TABLE customers DROP COLUMN full_name;
    END IF;
END $$;

ALTER TABLE customers
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL,
    DROP COLUMN IF EXISTS keycloak_user_id;

ALTER TABLE support_agents
    ADD COLUMN IF NOT EXISTS first_name VARCHAR(60),
    ADD COLUMN IF NOT EXISTS last_name VARCHAR(60),
    ADD COLUMN IF NOT EXISTS location VARCHAR(150);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'support_agents'
          AND column_name = 'full_name'
    ) THEN
        UPDATE support_agents
        SET first_name = COALESCE(first_name, split_part(btrim(full_name), ' ', 1)),
            last_name  = COALESCE(last_name, CASE
                             WHEN position(' ' IN btrim(full_name)) > 0
                                 THEN btrim(substring(btrim(full_name) FROM position(' ' IN btrim(full_name)) + 1))
                             ELSE ''
                         END);
        ALTER TABLE support_agents DROP COLUMN full_name;
    END IF;
END $$;

ALTER TABLE support_agents
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL,
    DROP COLUMN IF EXISTS keycloak_user_id;
