CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA ${flyway:defaultSchema};
CREATE EXTENSION IF NOT EXISTS fuzzystrmatch WITH SCHEMA ${flyway:defaultSchema};

CREATE FUNCTION ${flyway:defaultSchema}.lessoner_fold(value text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
AS $$ SELECT lower(${flyway:defaultSchema}.unaccent('${flyway:defaultSchema}.unaccent'::regdictionary, value)) $$;

-- Optimal string alignment distance <= k: levenshtein_less_equal (C) decides most pairs, since a transposition
-- costs 2 there; the matrix only runs when transpositions could close the gap.
CREATE FUNCTION ${flyway:defaultSchema}.lessoner_typo_within(a text, b text, k int) RETURNS boolean
    LANGUAGE plpgsql IMMUTABLE STRICT PARALLEL SAFE
AS $$
DECLARE
    la int := length(a);
    lb int := length(b);
    before_previous int[];
    previous int[];
    current_row int[];
    distance int;
BEGIN
    IF abs(la - lb) > k THEN
        RETURN false;
    END IF;
    IF ${flyway:defaultSchema}.levenshtein_less_equal(a, b, k) <= k THEN
        RETURN true;
    END IF;
    IF ${flyway:defaultSchema}.levenshtein_less_equal(a, b, 2 * k) > 2 * k THEN
        RETURN false;
    END IF;
    previous := array_fill(0, ARRAY[lb + 1], ARRAY[0]);
    FOR j IN 0..lb LOOP
        previous[j] := j;
    END LOOP;
    before_previous := previous;
    FOR i IN 1..la LOOP
        current_row := array_fill(0, ARRAY[lb + 1], ARRAY[0]);
        current_row[0] := i;
        FOR j IN 1..lb LOOP
            distance := least(
                previous[j] + 1,
                current_row[j - 1] + 1,
                previous[j - 1] + CASE WHEN substr(a, i, 1) = substr(b, j, 1) THEN 0 ELSE 1 END
            );
            IF i > 1 AND j > 1 AND substr(a, i, 1) = substr(b, j - 1, 1) AND substr(a, i - 1, 1) = substr(b, j, 1) THEN
                distance := least(distance, before_previous[j - 2] + 1);
            END IF;
            current_row[j] := distance;
        END LOOP;
        before_previous := previous;
        previous := current_row;
    END LOOP;
    RETURN previous[lb] <= k;
END
$$;

CREATE FUNCTION ${flyway:defaultSchema}.lessoner_text_matches(value text, query text) RETURNS boolean
    LANGUAGE sql STABLE PARALLEL SAFE
AS $$
    WITH folded AS (
        SELECT ${flyway:defaultSchema}.lessoner_fold(value) AS text, ${flyway:defaultSchema}.lessoner_fold(query) AS query
    ),
    tokens AS (
        SELECT token
        FROM folded, regexp_split_to_table(folded.query, '[^[:alnum:]'']+') AS token
        WHERE token <> ''
    ),
    words AS (
        SELECT word
        FROM folded, regexp_split_to_table(folded.text, '[^[:alnum:]'']+') AS word
        WHERE word <> ''
    )
    SELECT coalesce(
        (SELECT folded.query <> '' AND strpos(folded.text, folded.query) > 0 FROM folded), false
    ) OR (
        EXISTS (SELECT 1 FROM tokens)
        AND NOT EXISTS (
            SELECT 1
            FROM tokens
            WHERE NOT EXISTS (
                SELECT 1
                FROM words
                WHERE starts_with(word, token)
                   OR (
                       length(token) >= 5
                       AND (
                           ${flyway:defaultSchema}.lessoner_typo_within(
                               token, word, CASE WHEN length(token) >= 8 THEN 2 ELSE 1 END
                           )
                           OR ${flyway:defaultSchema}.lessoner_typo_within(
                               token, left(word, length(token)), CASE WHEN length(token) >= 8 THEN 2 ELSE 1 END
                           )
                       )
                   )
            )
        )
    )
$$;
