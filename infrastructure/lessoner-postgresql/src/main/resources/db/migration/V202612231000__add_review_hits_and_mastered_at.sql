ALTER TABLE review_item
    ADD COLUMN hits        INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN mastered_at TIMESTAMPTZ;

-- Only the answers given since the entry was last new count: editing its sentences starts it over
WITH last_new AS (
    SELECT entry_id, max(answered_at) AS since
    FROM practice_question
    WHERE answered_at IS NOT NULL AND level_before IS NULL
    GROUP BY entry_id
), history AS (
    SELECT q.entry_id,
           count(*) FILTER (WHERE q.grade <> 'WRONG') AS hits,
           max(q.answered_at) FILTER (WHERE q.mastered_after AND q.mastered_before IS NOT TRUE) AS mastered_at
    FROM practice_question q
    LEFT JOIN last_new n ON n.entry_id = q.entry_id
    WHERE q.answered_at IS NOT NULL AND (n.since IS NULL OR q.answered_at >= n.since)
    GROUP BY q.entry_id
)
UPDATE review_item r
SET hits        = h.hits,
    mastered_at = CASE WHEN r.mastered THEN h.mastered_at END
FROM history h
WHERE h.entry_id = r.entry_id;

UPDATE review_item SET mastered_at = reviewed_at WHERE mastered AND mastered_at IS NULL;

ALTER TABLE review_item
    ADD CONSTRAINT ck_review_item_mastered_at CHECK (mastered = (mastered_at IS NOT NULL));
