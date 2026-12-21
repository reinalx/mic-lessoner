CREATE TABLE review_item (
    entry_id    UUID        PRIMARY KEY REFERENCES entry (id) ON DELETE CASCADE,
    owner_id    UUID        NOT NULL,
    level       SMALLINT    NOT NULL,
    mastered    BOOLEAN     NOT NULL,
    reviewed_at TIMESTAMPTZ NOT NULL,
    due_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_review_item_level CHECK (level BETWEEN 1 AND 5),
    CONSTRAINT ck_review_item_due_after_reviewed CHECK (due_at > reviewed_at)
);

CREATE INDEX ix_review_item_owner_due_at ON review_item (owner_id, due_at);
