package com.firefighters.auth.impl;

import com.firefighters.auth.dao.AccountTokenRepository;
import com.firefighters.auth.dao.RegistrationEmailRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scheduled removal of expired account tokens and queued emails, retaining tokens whose resend cooldown is active.
 *
 * @see com.firefighters.auth.dao.AccountTokenRepository#deleteExpired(java.time.Instant)
 */
@Service
public class ExpiredTokenCleanup {
    private static final Logger LOG = LoggerFactory.getLogger(ExpiredTokenCleanup.class);
    private final AccountTokenRepository tokens;
    private final RegistrationEmailRepository emails;

    public ExpiredTokenCleanup(AccountTokenRepository tokens, RegistrationEmailRepository emails) {
        this.tokens = tokens;
        this.emails = emails;
    }

    /**
     * Removes expired outbox jobs and tokens whose expiry and resend cooldown have both ended, in one transaction.
     */
    @Scheduled(fixedDelayString = "${firefighters.auth.token-cleanup-interval:1h}",
        initialDelayString = "${firefighters.auth.token-cleanup-interval:1h}")
    @Transactional
    public void cleanup() {
        var now = Instant.now();
        // Expired tokens still enforce resend cooldowns until resendAvailableAt.
        int deletedTokens = tokens.deleteExpired(now);
        int deletedEmails = emails.deleteExpired(now);
        LOG.info("Expired token cleanup removed {} tokens and {} queued emails", deletedTokens, deletedEmails);
    }
}
