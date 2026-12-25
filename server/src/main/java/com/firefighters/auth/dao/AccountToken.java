package com.firefighters.auth.dao;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("account_tokens")
public record AccountToken(@Id String tokenHash, String username, TokenPurpose purpose, String targetEmail,
        Instant issuedAt, Instant expiresAt, Instant resendAvailableAt) {}
