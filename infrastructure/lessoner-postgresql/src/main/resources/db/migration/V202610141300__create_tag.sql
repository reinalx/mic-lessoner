CREATE TABLE tag (
    id         UUID        PRIMARY KEY,
    owner_id   UUID        NOT NULL,
    name       VARCHAR(40) NOT NULL,
    color      VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX uk_tag_owner_name ON tag (owner_id, lower(name));

CREATE TABLE entry_tag (
    entry_id UUID NOT NULL REFERENCES entry (id) ON DELETE CASCADE,
    tag_id   UUID NOT NULL REFERENCES tag (id),
    PRIMARY KEY (entry_id, tag_id)
);
CREATE INDEX ix_entry_tag_tag ON entry_tag (tag_id);

CREATE TABLE tag_catalog_seed (
    owner_id  UUID        PRIMARY KEY,
    seeded_at TIMESTAMPTZ NOT NULL
);
