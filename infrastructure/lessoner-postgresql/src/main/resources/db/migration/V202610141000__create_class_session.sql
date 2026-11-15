CREATE TABLE class_session (
    id         UUID          PRIMARY KEY,
    owner_id   UUID          NOT NULL,
    title      VARCHAR(120),
    note       VARCHAR(1000),
    started_at TIMESTAMPTZ   NOT NULL,
    ended_at   TIMESTAMPTZ,
    CONSTRAINT ck_class_session_ended_after_started CHECK (ended_at IS NULL OR ended_at >= started_at)
);

CREATE UNIQUE INDEX ux_class_session_active_owner ON class_session (owner_id) WHERE ended_at IS NULL;
