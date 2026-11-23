CREATE INDEX ix_entry_owner_occurred_at
    ON entry (owner_id, occurred_at DESC, created_at DESC, id DESC);
