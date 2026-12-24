CREATE TABLE email_confirmation_codes (
    token_hash VARCHAR(100) PRIMARY KEY,
    username VARCHAR(40) NOT NULL REFERENCES email_confirmations(username) ON DELETE CASCADE,
    expires_at TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX email_confirmation_codes_account_expiry ON email_confirmation_codes(username, expires_at);

INSERT INTO email_confirmation_codes (token_hash, username, expires_at)
    SELECT token_hash, username, expires_at FROM email_confirmations;
ALTER TABLE email_confirmations DROP COLUMN token_hash;

-- Recreate the outbox without the per-account UNIQUE constraint. Its generated
-- constraint name differs between PostgreSQL and H2, so do not hardcode it.
ALTER TABLE email_confirmations_outbox RENAME TO email_confirmations_outbox_previous;
CREATE TABLE email_confirmations_outbox (
    id VARCHAR(36) PRIMARY KEY,
    username VARCHAR(40) NOT NULL REFERENCES accounts(username),
    email VARCHAR(254) NOT NULL,
    token VARCHAR(10) NOT NULL,
    token_hash VARCHAR(100) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    available_at TIMESTAMP NOT NULL,
    lease_until TIMESTAMP NOT NULL,
    lease_owner VARCHAR(36),
    attempts INTEGER NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0
);
INSERT INTO email_confirmations_outbox
    (id, username, email, token, token_hash, expires_at, available_at, lease_until, lease_owner, attempts, version)
    SELECT id, username, email, token, token_hash, expires_at, available_at, lease_until, lease_owner, attempts, version
    FROM email_confirmations_outbox_previous;
DROP TABLE email_confirmations_outbox_previous;
CREATE INDEX email_confirmations_outbox_due ON email_confirmations_outbox(available_at, lease_until);
CREATE INDEX email_confirmations_outbox_username ON email_confirmations_outbox(username);
