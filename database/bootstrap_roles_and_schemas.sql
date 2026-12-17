-- Run against an already-created, dedicated `minhas_financas` database as
-- its PostgreSQL administrator. This file is intentionally not idempotent.
-- Do not put database passwords in this file or in the Android application.

REVOKE ALL ON DATABASE minhas_financas FROM PUBLIC;

CREATE ROLE janio
    LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT;
CREATE ROLE mariana
    LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT;

GRANT CONNECT ON DATABASE minhas_financas TO janio;
GRANT CONNECT ON DATABASE minhas_financas TO mariana;

REVOKE ALL ON SCHEMA public FROM PUBLIC;
REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA public FROM PUBLIC;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public FROM PUBLIC;
CREATE SCHEMA janio AUTHORIZATION janio;
CREATE SCHEMA mariana AUTHORIZATION mariana;

REVOKE ALL ON SCHEMA janio FROM PUBLIC;
REVOKE ALL ON SCHEMA mariana FROM PUBLIC;
REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA janio FROM PUBLIC;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA janio FROM PUBLIC;
REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA mariana FROM PUBLIC;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA mariana FROM PUBLIC;
REVOKE ALL ON SCHEMA janio FROM mariana;
REVOKE ALL ON SCHEMA mariana FROM janio;

REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA janio FROM mariana;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA janio FROM mariana;
REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA mariana FROM janio;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA mariana FROM janio;

GRANT USAGE, CREATE ON SCHEMA janio TO janio;
GRANT USAGE, CREATE ON SCHEMA mariana TO mariana;

ALTER ROLE janio SET search_path = janio, pg_catalog;
ALTER ROLE mariana SET search_path = mariana, pg_catalog;

ALTER DEFAULT PRIVILEGES FOR ROLE janio IN SCHEMA janio
    GRANT ALL PRIVILEGES ON TABLES TO janio;
ALTER DEFAULT PRIVILEGES FOR ROLE janio IN SCHEMA janio
    GRANT ALL PRIVILEGES ON SEQUENCES TO janio;
ALTER DEFAULT PRIVILEGES FOR ROLE mariana IN SCHEMA mariana
    GRANT ALL PRIVILEGES ON TABLES TO mariana;
ALTER DEFAULT PRIVILEGES FOR ROLE mariana IN SCHEMA mariana
    GRANT ALL PRIVILEGES ON SEQUENCES TO mariana;

SET ROLE janio;
SET search_path = janio, pg_catalog;
CREATE TABLE categories (
    id UUID PRIMARY KEY,
    name VARCHAR(60) NOT NULL,
    icon_key VARCHAR(40) NOT NULL,
    color_hex VARCHAR(7) NOT NULL CHECK (color_hex ~ '^#[0-9A-Fa-f]{6}$'),
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_categories_name ON categories (lower(name));
CREATE TABLE expenses (
    id UUID PRIMARY KEY,
    category_id UUID NOT NULL REFERENCES categories(id),
    title VARCHAR(120) NOT NULL,
    description VARCHAR(1000) NOT NULL DEFAULT '',
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    expense_date DATE NOT NULL,
    payment_method VARCHAR(30) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (payment_method IN ('UNKNOWN', 'PIX', 'DEBIT', 'CREDIT', 'CREDIT_INSTALLMENTS', 'CASH', 'BOLETO')),
    installment_count INTEGER NOT NULL DEFAULT 1
        CHECK ((payment_method = 'CREDIT_INSTALLMENTS' AND installment_count BETWEEN 2 AND 36)
            OR (payment_method <> 'CREDIT_INSTALLMENTS' AND installment_count = 1)),
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);
CREATE INDEX ix_expenses_date ON expenses (expense_date DESC) WHERE deleted_at IS NULL;
CREATE TABLE credit_cards (
    id UUID PRIMARY KEY,
    name VARCHAR(60) NOT NULL,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_credit_cards_name ON credit_cards (lower(name));
CREATE TABLE credit_card_payments (
    id UUID PRIMARY KEY,
    card_id UUID NOT NULL REFERENCES credit_cards(id),
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    paid_date DATE NOT NULL,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_credit_card_payments_paid_date ON credit_card_payments (paid_date DESC);
CREATE INDEX ix_credit_card_payments_card_id ON credit_card_payments (card_id);
RESET ROLE;

SET ROLE mariana;
SET search_path = mariana, pg_catalog;
CREATE TABLE categories (
    id UUID PRIMARY KEY,
    name VARCHAR(60) NOT NULL,
    icon_key VARCHAR(40) NOT NULL,
    color_hex VARCHAR(7) NOT NULL CHECK (color_hex ~ '^#[0-9A-Fa-f]{6}$'),
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_categories_name ON categories (lower(name));
CREATE TABLE expenses (
    id UUID PRIMARY KEY,
    category_id UUID NOT NULL REFERENCES categories(id),
    title VARCHAR(120) NOT NULL,
    description VARCHAR(1000) NOT NULL DEFAULT '',
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    expense_date DATE NOT NULL,
    payment_method VARCHAR(30) NOT NULL DEFAULT 'UNKNOWN'
        CHECK (payment_method IN ('UNKNOWN', 'PIX', 'DEBIT', 'CREDIT', 'CREDIT_INSTALLMENTS', 'CASH', 'BOLETO')),
    installment_count INTEGER NOT NULL DEFAULT 1
        CHECK ((payment_method = 'CREDIT_INSTALLMENTS' AND installment_count BETWEEN 2 AND 36)
            OR (payment_method <> 'CREDIT_INSTALLMENTS' AND installment_count = 1)),
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);
CREATE INDEX ix_expenses_date ON expenses (expense_date DESC) WHERE deleted_at IS NULL;
CREATE TABLE credit_cards (
    id UUID PRIMARY KEY,
    name VARCHAR(60) NOT NULL,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_credit_cards_name ON credit_cards (lower(name));
CREATE TABLE credit_card_payments (
    id UUID PRIMARY KEY,
    card_id UUID NOT NULL REFERENCES credit_cards(id),
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    paid_date DATE NOT NULL,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_credit_card_payments_paid_date ON credit_card_payments (paid_date DESC);
CREATE INDEX ix_credit_card_payments_card_id ON credit_card_payments (card_id);
RESET ROLE;

-- psql prompts for the passwords without adding them to shell history.
\password janio
\password mariana
