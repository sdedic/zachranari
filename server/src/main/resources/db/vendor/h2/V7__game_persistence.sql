CREATE TABLE games (
    id VARCHAR(36) PRIMARY KEY,
    owner_id VARCHAR(40) NOT NULL REFERENCES accounts(username) ON DELETE CASCADE,
    phase VARCHAR(16) NOT NULL CHECK (phase IN ('SETUP', 'ADVERTISED', 'RUNNING', 'TERMINATED', 'ABANDONED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    active_owner_id VARCHAR(40) UNIQUE,
    name TEXT,
    players INTEGER NOT NULL CHECK (players BETWEEN 1 AND 8),
    humans INTEGER NOT NULL CHECK (humans BETWEEN 1 AND players),
    ai_count INTEGER NOT NULL CHECK (ai_count >= 0 AND ai_count <= players - humans),
    ai_policy VARCHAR(16) NOT NULL CHECK (ai_policy IN ('REPLACE', 'STRICT', 'AUTOFILL')),
    firefighters INTEGER NOT NULL CHECK (firefighters BETWEEN 1 AND 8 AND firefighters >= players),
    mode VARCHAR(16) NOT NULL CHECK (mode IN ('FAMILY', 'REGULAR')),
    difficulty VARCHAR(16) NOT NULL CHECK (difficulty IN ('FAMILY', 'BASIC', 'ADVANCED', 'HERO')),
    random_roles BOOLEAN NOT NULL,
    specialists BOOLEAN NOT NULL,
    available INTEGER NOT NULL,
    config BINARY LARGE OBJECT NOT NULL,
    CONSTRAINT games_active_owner CHECK (
        (phase IN ('SETUP', 'ADVERTISED', 'RUNNING') AND active_owner_id IS NOT NULL AND active_owner_id = owner_id)
        OR (phase IN ('TERMINATED', 'ABANDONED') AND active_owner_id IS NULL)
    ),
    CONSTRAINT games_available CHECK (
        (ai_policy = 'REPLACE' AND available = players - humans)
        OR (ai_policy IN ('STRICT', 'AUTOFILL') AND available = players - humans - ai_count)
    )
);

CREATE INDEX games_discovery ON games(phase, available);
