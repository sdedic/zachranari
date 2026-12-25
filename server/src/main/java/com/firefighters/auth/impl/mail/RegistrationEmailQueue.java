package com.firefighters.auth.impl.mail;

import com.firefighters.auth.impl.EmailDeliveryProperties;
import com.firefighters.dao.auth.AccountRepository;
import com.firefighters.dao.auth.AccountTokenRepository;
import com.firefighters.dao.auth.TokenPurpose;
import com.firefighters.dao.signup.RegistrationEmail;
import com.firefighters.dao.signup.RegistrationEmailRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    @Transactional
    public void complete(RegistrationEmail claimed) {
        emails.findByIdAndUsername(claimed.id(), claimed.username())
            .filter(current -> claimed.leaseOwner().equals(current.leaseOwner()))
            .ifPresent(emails::delete);
    }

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
