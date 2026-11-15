CREATE INDEX ix_class_session_owner_finished_started_at
    ON class_session (owner_id, started_at DESC, id DESC)
    WHERE ended_at IS NOT NULL;
