CREATE TABLE login_attempt (
    username        VARCHAR(100) PRIMARY KEY,
    failed_attempts INTEGER      NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ  NOT NULL
);
