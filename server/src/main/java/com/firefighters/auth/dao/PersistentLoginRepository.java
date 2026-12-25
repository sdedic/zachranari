package com.firefighters.auth.dao;

import java.util.List;
import java.util.Optional;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;

public interface PersistentLoginRepository extends CrudRepository<PersistentLogin, String> {
    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<PersistentLogin> findBySeries(String series);

    List<PersistentLogin> findByUsername(String username);

    long countByUsername(String username);

    void deleteByUsername(String username);
}
