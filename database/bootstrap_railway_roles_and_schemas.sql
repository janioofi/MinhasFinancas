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
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);
CREATE INDEX ix_expenses_date ON expenses (expense_date DESC) WHERE deleted_at IS NULL;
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
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);
CREATE INDEX ix_expenses_date ON expenses (expense_date DESC) WHERE deleted_at IS NULL;
RESET ROLE;

-- psql prompts for the passwords without adding them to shell history.
\password janio
\password mariana
