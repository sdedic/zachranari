package com.firefighters.dao.signup;

import java.time.Instant;
import com.firefighters.dao.auth.TokenPurpose;
import java.util.List;
import java.util.Optional;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;

public interface RegistrationEmailRepository extends CrudRepository<RegistrationEmail, String>,
        PagingAndSortingRepository<RegistrationEmail, String>, RegistrationEmailQueries {

    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<RegistrationEmail> findByIdAndUsername(String id, String username);

    List<RegistrationEmail> findByUsername(String username);

    void deleteByUsername(String username);

    void deleteByUsernameAndPurpose(String username, TokenPurpose purpose);

    @Modifying
    @Query("DELETE FROM email_confirmations_outbox WHERE expires_at <= :now")
    int deleteExpired(Instant now);
}
