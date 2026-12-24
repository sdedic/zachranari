CREATE TABLE account_profiles (
    username VARCHAR(40) PRIMARY KEY REFERENCES accounts(username),
    title VARCHAR(120) NOT NULL DEFAULT '',
    version BIGINT NOT NULL DEFAULT 0
);

INSERT INTO account_profiles (username) SELECT username FROM accounts;
