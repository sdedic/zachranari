package com.firefighters.auth.dao;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;

/**
 * Bounded delivery-candidate lookup used by the registration email worker.
 * Selection does not reserve a job; the queue must revalidate and claim each candidate.
 */
public interface RegistrationEmailQueries {
    /**
     * Selects jobs whose availability and lease expiry are at or before now; does not claim them.
     * @param now inclusive due-time cutoff
     * @param pageable batch size, offset, and ordering
     * @return candidates that the queue must revalidate before sending
     */
    List<RegistrationEmail> findReadyForDelivery(Instant now, Pageable pageable);
}
