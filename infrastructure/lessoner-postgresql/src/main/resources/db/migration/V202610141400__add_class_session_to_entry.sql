ALTER TABLE entry
    ADD COLUMN class_session_id UUID
        CONSTRAINT fk_entry_class_session REFERENCES class_session (id);

CREATE INDEX ix_entry_class_session_occurred_at
    ON entry (class_session_id, occurred_at DESC, created_at DESC)
    WHERE class_session_id IS NOT NULL;
