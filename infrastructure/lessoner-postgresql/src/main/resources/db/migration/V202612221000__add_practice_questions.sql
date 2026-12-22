ALTER TABLE practice_test
    ADD COLUMN outcome VARCHAR(16),
    ADD CONSTRAINT ck_practice_test_outcome CHECK (outcome IN ('COMPLETED', 'ABANDONED')),
    ADD CONSTRAINT ck_practice_test_outcome_when_ended CHECK ((outcome IS NULL) = (ended_at IS NULL));

ALTER TABLE review_item
    ADD COLUMN lapses                 INTEGER  NOT NULL DEFAULT 0,
    ADD COLUMN writing_failure_streak SMALLINT NOT NULL DEFAULT 0,
    ADD COLUMN recovery_hits          SMALLINT NOT NULL DEFAULT 0;

CREATE TABLE practice_question (
    id              UUID        PRIMARY KEY,
    test_id         UUID        NOT NULL REFERENCES practice_test (id) ON DELETE CASCADE,
    position        SMALLINT    NOT NULL,
    entry_id        UUID        REFERENCES entry (id) ON DELETE SET NULL,
    entry_type      VARCHAR(16) NOT NULL,
    original_text   TEXT        NOT NULL,
    corrected_text  TEXT        NOT NULL,
    explanation     TEXT,
    exercise        JSONB       NOT NULL,
    state           VARCHAR(16) NOT NULL,
    written_attempt TEXT[],
    response        TEXT[],
    grade           VARCHAR(24),
    hint_used       BOOLEAN,
    elapsed_ms      INTEGER     NOT NULL,
    answered_at     TIMESTAMPTZ,
    level_before    SMALLINT,
    mastered_before BOOLEAN,
    level_after     SMALLINT,
    mastered_after  BOOLEAN,
    CONSTRAINT ux_practice_question_position UNIQUE (test_id, position),
    CONSTRAINT ck_practice_question_state CHECK (state IN ('PENDING', 'WRITE_FAILED', 'ANSWERED', 'SKIPPED')),
    CONSTRAINT ck_practice_question_answered CHECK ((state = 'ANSWERED') = (answered_at IS NOT NULL))
);

CREATE INDEX ix_practice_question_entry ON practice_question (entry_id);
