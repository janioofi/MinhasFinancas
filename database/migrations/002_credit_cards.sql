-- Run this script once for each existing user schema.
-- In DBeaver, select the target schema (for example: janio) before executing.
-- The schema name is also the PostgreSQL login used by the app.

CREATE TABLE IF NOT EXISTS credit_cards (
    id UUID PRIMARY KEY,
    name VARCHAR(60) NOT NULL,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_credit_cards_name
    ON credit_cards (lower(name));

CREATE TABLE IF NOT EXISTS credit_card_payments (
    id UUID PRIMARY KEY,
    card_id UUID NOT NULL REFERENCES credit_cards(id),
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    paid_date DATE NOT NULL,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_credit_card_payments_paid_date
    ON credit_card_payments (paid_date DESC);
CREATE INDEX IF NOT EXISTS ix_credit_card_payments_card_id
    ON credit_card_payments (card_id);

DO $$
DECLARE
    target_schema TEXT := current_schema();
BEGIN
    IF target_schema IS NULL THEN
        RAISE EXCEPTION 'Selecione o schema da conta antes de executar esta migration.';
    END IF;
    EXECUTE format(
        'GRANT ALL PRIVILEGES ON TABLE %I.credit_cards, %I.credit_card_payments TO %I',
        target_schema, target_schema, target_schema
    );
END
$$;
