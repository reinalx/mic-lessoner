CREATE TABLE entry (
    id                  UUID         PRIMARY KEY,
    owner_id            UUID         NOT NULL,
    original_text       VARCHAR(500) NOT NULL,
    corrected_text      VARCHAR(500) NOT NULL,
    explanation         VARCHAR(2000),
    occurred_at         TIMESTAMPTZ  NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    idempotency_key     UUID         NOT NULL,
    request_fingerprint CHAR(64)     NOT NULL,
    CONSTRAINT uk_entry_owner_idempotency_key UNIQUE (owner_id, idempotency_key)
);
