ALTER TABLE games DROP CONSTRAINT games_active_owner;
ALTER TABLE games DROP COLUMN active_owner_id;
ALTER TABLE games ADD COLUMN active_owner_id VARCHAR(40) GENERATED ALWAYS AS (
    CASE WHEN phase IN ('SETUP', 'ADVERTISED', 'RUNNING') THEN owner_id ELSE NULL END
);
ALTER TABLE games ADD CONSTRAINT games_one_active_owner UNIQUE NULLS DISTINCT (active_owner_id);
