package com.firefighters.auth.impl.mail;

import com.firefighters.auth.impl.EmailDeliveryProperties;
import com.firefighters.auth.dao.AccountRepository;
import com.firefighters.auth.dao.AccountTokenRepository;
import com.firefighters.auth.dao.TokenPurpose;
import com.firefighters.auth.dao.RegistrationEmail;
import com.firefighters.auth.dao.RegistrationEmailRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional validation and lease management for email jobs used by {@link RegistrationEmailWorker}.
 * Claims lock the account before the outbox row; completion/retry only affect the matching lease owner.
 */
@Service
public class RegistrationEmailQueue {
    private final RegistrationEmailRepository emails;
    private final AccountRepository accounts;
    private final AccountTokenRepository codes;
    private final EmailDeliveryProperties settings;

    public RegistrationEmailQueue(RegistrationEmailRepository emails, AccountRepository accounts,
            AccountTokenRepository codes, EmailDeliveryProperties settings) {
        this.emails = emails;
        this.accounts = accounts;
        this.codes = codes;
        this.settings = settings;
    }

    /**
     * Rechecks a candidate under account/outbox locks and reserves it for one delivery attempt.
     * Deletes jobs whose account/code/destination/expiry is no longer valid; leaves future or actively leased jobs unclaimed.
     * @param candidate job selected earlier; its persisted state is reloaded
     * @return saved job with a new claim ID, lease expiry, and incremented attempt count, or null when skipped/deleted
     */
    @Transactional
    public RegistrationEmail claim(RegistrationEmail candidate) {
        // Keep the account-before-outbox lock order used by registration/resend.
        var account = accounts.findForUpdateByUsername(candidate.username()).orElse(null);
        var current = emails.findByIdAndUsername(candidate.id(), candidate.username()).orElse(null);
        if (current == null) return null;
        var now = Instant.now();
        var code = codes.findById(current.tokenHash()).orElse(null);
        if (account == null || !now.isBefore(current.expiresAt())
                || code == null || !code.username().equals(current.username()) || !now.isBefore(code.expiresAt())
                || code.purpose() != current.purpose() || !code.targetEmail().equals(current.email())
                || (code.purpose() == TokenPurpose.EMAIL_VERIFICATION
                    ? !code.targetEmail().equals(account.proposedEmail())
                    : !account.emailVerified() || !code.targetEmail().equals(account.email()))) {
            emails.delete(current);
            return null;
        }
        if (current.availableAt().isAfter(now) || current.leaseUntil().isAfter(now)) return null;
        return emails.save(current.claim(UUID.randomUUID().toString(), now.plus(settings.leaseDuration())));
    }

    /**
     * Deletes a successfully sent job only if the stored claim ID still matches.
     * A missing job or a lease taken over by another claim is left alone; SMTP has already completed before this call.
     * @param claimed job returned by {@link #claim(RegistrationEmail)}
     */
    @Transactional
    public void complete(RegistrationEmail claimed) {
        emails.findByIdAndUsername(claimed.id(), claimed.username())
            .filter(current -> claimed.leaseOwner().equals(current.leaseOwner()))
            .ifPresent(emails::delete);
    }

    /**
     * Reschedules a failed job only while its claim ID still matches; expired jobs are deleted.
     * Releases the lease and retains the same code, with availability capped at the job expiry.
     * @param claimed job whose SMTP attempt failed
     */
    @Transactional
    public void retry(RegistrationEmail claimed) {
        emails.findByIdAndUsername(claimed.id(), claimed.username())
            .filter(current -> claimed.leaseOwner().equals(current.leaseOwner()))
            .ifPresent(current -> {
                var now = Instant.now();
                if (!now.isBefore(current.expiresAt())) {
                    emails.delete(current);
                } else {
                    var next = now.plus(settings.retryDelay());
                    emails.save(current.retryAt(next.isBefore(current.expiresAt()) ? next : current.expiresAt()));
                }
            });
    }
}
