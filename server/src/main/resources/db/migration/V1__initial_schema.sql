CREATE TABLE accounts (
    username VARCHAR(40) PRIMARY KEY,
    password_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    email VARCHAR(254),
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX accounts_email_unique ON accounts(email);

CREATE TABLE persistent_logins (
    username VARCHAR(40) NOT NULL REFERENCES accounts(username),
    series VARCHAR(64) PRIMARY KEY,
    token VARCHAR(64) NOT NULL,
    last_used TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE email_confirmations (
    username VARCHAR(40) PRIMARY KEY REFERENCES accounts(username),
    token_hash VARCHAR(100) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    resend_available_at TIMESTAMP NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE email_confirmations_outbox (
    id VARCHAR(36) PRIMARY KEY,
    username VARCHAR(40) NOT NULL UNIQUE REFERENCES accounts(username),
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
CREATE INDEX email_confirmations_outbox_due ON email_confirmations_outbox(available_at, lease_until);
