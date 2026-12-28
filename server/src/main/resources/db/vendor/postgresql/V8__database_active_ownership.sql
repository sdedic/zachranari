CREATE UNIQUE INDEX games_one_active_owner ON games(owner_id)
    WHERE phase IN ('SETUP', 'ADVERTISED', 'RUNNING');
ALTER TABLE games DROP CONSTRAINT games_active_owner;
ALTER TABLE games DROP COLUMN active_owner_id;
