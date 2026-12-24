ALTER TABLE accounts ADD COLUMN proposed_email VARCHAR(254);
ALTER TABLE accounts ADD COLUMN password_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE accounts ADD COLUMN password_lockout_until TIMESTAMP;
ALTER TABLE accounts ADD COLUMN email_confirmation_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE accounts ADD COLUMN password_recovery_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE accounts ADD COLUMN credentials_version BIGINT NOT NULL DEFAULT 0;
UPDATE accounts SET proposed_email = email WHERE email_verified = FALSE;
UPDATE accounts SET email_confirmation_attempts =
    (SELECT attempts FROM email_confirmations WHERE email_confirmations.username = accounts.username)
    WHERE EXISTS (SELECT 1 FROM email_confirmations WHERE email_confirmations.username = accounts.username);

CREATE TABLE account_tokens (
    token_hash VARCHAR(100) PRIMARY KEY,
    username VARCHAR(40) NOT NULL REFERENCES accounts(username),
    purpose VARCHAR(32) NOT NULL,
    target_email VARCHAR(254) NOT NULL,
    issued_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    resend_available_at TIMESTAMP NOT NULL
);
CREATE INDEX account_tokens_latest ON account_tokens(username, purpose, issued_at, expires_at);
INSERT INTO account_tokens (token_hash, username, purpose, target_email, issued_at, expires_at, resend_available_at)
    SELECT code.token_hash, code.username, 'EMAIL_VERIFICATION', COALESCE(account.email, ''),
        CURRENT_TIMESTAMP, code.expires_at, confirmation.resend_available_at
    FROM email_confirmation_codes code
    JOIN accounts account ON account.username = code.username
    JOIN email_confirmations confirmation ON confirmation.username = code.username;
DROP TABLE email_confirmation_codes;
DROP TABLE email_confirmations;

ALTER TABLE email_confirmations_outbox ADD COLUMN purpose VARCHAR(32) NOT NULL DEFAULT 'EMAIL_VERIFICATION';
