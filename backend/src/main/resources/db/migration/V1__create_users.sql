CREATE TABLE users (
    id         UUID PRIMARY KEY,
    -- Always stored trimmed and lowercase.
    email      VARCHAR(100) NOT NULL UNIQUE,
    first_name VARCHAR(100) NOT NULL,
    last_name  VARCHAR(100) NOT NULL,
    -- A bcrypt hash, never the password itself.
    password   VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL
);
