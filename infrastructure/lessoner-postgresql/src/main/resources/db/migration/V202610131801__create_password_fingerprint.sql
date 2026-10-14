CREATE TABLE password_fingerprint (
    owner_id    UUID        PRIMARY KEY,
    fingerprint CHAR(64)    NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL
);
