-- Run inside the existing Railway `railway` database as its administrator.
-- This file is intentionally not idempotent. Review it before running.
-- It does not change the `public` schema or existing database privileges.
-- Passwords are entered interactively by psql and are not stored here.

CREATE ROLE janio
    LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT;
CREATE ROLE mariana
    LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT;

GRANT CONNECT ON DATABASE railway TO janio;
GRANT CONNECT ON DATABASE railway TO mariana;

CREATE SCHEMA janio AUTHORIZATION janio;
CREATE SCHEMA mariana AUTHORIZATION mariana;

ALTER ROLE janio SET search_path = janio, pg_catalog;
ALTER ROLE mariana SET search_path = mariana, pg_catalog;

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
