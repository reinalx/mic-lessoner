ALTER TABLE tag ADD COLUMN deleted_at TIMESTAMPTZ;

DROP INDEX uk_tag_owner_name;

CREATE UNIQUE INDEX uk_tag_owner_folded_name ON tag (owner_id, ${flyway:defaultSchema}.lessoner_fold(name));
