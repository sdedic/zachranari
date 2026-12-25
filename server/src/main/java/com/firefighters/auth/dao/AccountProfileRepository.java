package com.firefighters.auth.dao;

import org.springframework.data.repository.CrudRepository;

/**
 * Stores editable {@link AccountProfile} rows for {@link com.firefighters.auth.AccountManagement}.
 */
public interface AccountProfileRepository extends CrudRepository<AccountProfile, String> {}
