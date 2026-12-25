package com.firefighters.auth.impl.mail;

import com.firefighters.auth.dao.RegistrationEmailRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Delivers claimed confirmation/recovery emails without holding database transactions during SMTP.
 * Uses {@link RegistrationEmailQueue} for reservation, acknowledgement, and retry.
 */
@Service
public class RegistrationEmailWorker {
    private static final Logger LOG = LoggerFactory.getLogger(RegistrationEmailWorker.class);
    private final RegistrationEmailRepository emails;
    private final RegistrationEmailQueue queue;
    private final ConfirmationMailer mail;

    public RegistrationEmailWorker(RegistrationEmailRepository emails, RegistrationEmailQueue queue, ConfirmationMailer mail) {
        this.emails = emails;
        this.queue = queue;
        this.mail = mail;
    }

    // Fail fast if a caller accidentally tries to deliver inside its database transaction.
    /**
     * Attempts at most ten due candidates ordered by availability, using separate claim/complete/retry transactions.
     * SMTP failures are caught and scheduled for retry. A crash after sending but before completion can cause duplicate delivery.
     * @return number of jobs claimed for attempted delivery, including failed SMTP attempts
     * @throws IllegalTransactionStateException if called within a transaction or transaction-synchronization scope
     */
    public int deliverPending() {
        // Avoid even an empty transaction-synchronization scope retaining a JDBC connection.
        if (TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalTransactionStateException("Email delivery must run outside a transaction scope");
        }
        int attempted = 0;
        var now = Instant.now();
        var batch = PageRequest.of(0, 10, Sort.by("availableAt").ascending());
        for (var candidate : emails.findReadyForDelivery(now, batch)) {
            var claimed = queue.claim(candidate);
            if (claimed == null) continue;
            attempted++;
            try {
                // claim() has committed: no row lock or transaction is held during SMTP.
                mail.send(claimed.email(), claimed.username(), claimed.token(), claimed.expiresAt(), claimed.purpose());
            } catch (MailException ex) {
                queue.retry(claimed);
                LOG.warn("Registration email delivery failed; retry scheduled for job {}", claimed.id());
                continue;
            }
            queue.complete(claimed);
        }
        return attempted;
    }
}
