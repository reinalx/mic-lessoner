CREATE TABLE practice_test (
    id               UUID        PRIMARY KEY,
    owner_id         UUID        NOT NULL,
    started_at       TIMESTAMPTZ NOT NULL,
    questions        SMALLINT    NOT NULL,
    answered         SMALLINT    NOT NULL,
    last_answered_at TIMESTAMPTZ,
    ended_at         TIMESTAMPTZ,
    CONSTRAINT ck_practice_test_questions CHECK (questions BETWEEN 1 AND 20),
    CONSTRAINT ck_practice_test_answered CHECK (answered BETWEEN 0 AND questions),
    CONSTRAINT ck_practice_test_ended_after_started CHECK (ended_at IS NULL OR ended_at >= started_at)
);

CREATE UNIQUE INDEX ux_practice_test_in_progress_owner ON practice_test (owner_id) WHERE ended_at IS NULL;

CREATE INDEX ix_practice_test_owner_last_answered_at ON practice_test (owner_id, last_answered_at);
