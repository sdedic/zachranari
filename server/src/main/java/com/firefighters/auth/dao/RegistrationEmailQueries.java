package com.firefighters.auth.dao;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface RegistrationEmailQueries {
    List<RegistrationEmail> findReadyForDelivery(Instant now, Pageable pageable);
}
