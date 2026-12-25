package com.firefighters.auth.dao;

import java.util.Optional;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;

public interface AccountRepository extends CrudRepository<Account, String> {
    Optional<Account> findByUsername(String username);
    Optional<Account> findByEmail(String email);

    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<Account> findForUpdateByUsername(String username);
}
