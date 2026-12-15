-- V1: users (master plan C3, C6.6).
-- Runs as ledgercore_owner (Flyway). ${appRole} is the Flyway placeholder for ledgercore_app.

CREATE TABLE users (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,           -- BCrypt hash only, never the password
    full_name     VARCHAR(120) NOT NULL,
    role          VARCHAR(10)  NOT NULL DEFAULT 'USER'
                  CONSTRAINT users_role_ck CHECK (role IN ('USER', 'ADMIN')),
    enabled       BOOLEAN      NOT NULL DEFAULT true,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Case-insensitive uniqueness: "A@x.com" and "a@x.com" are the same person.
-- The application also stores emails lower-cased; this index is the race-proof backstop.
CREATE UNIQUE INDEX users_email_lower_uq ON users (lower(email));

-- Grants (C6.6). The app role can NOT insert role or enabled: they always take their defaults
-- (USER, true), so no SQL the application runs can create an ADMIN. Admins come only from the
-- owner-credential bootstrap (C10). No DELETE.
GRANT SELECT ON users TO ${appRole};
GRANT INSERT (id, email, password_hash, full_name, created_at) ON users TO ${appRole};
GRANT UPDATE (full_name, password_hash, enabled) ON users TO ${appRole};
