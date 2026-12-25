package com.firefighters.auth.dao;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Editable account_profiles row stored by {@link AccountProfileRepository}.
 *
 * @param username account primary/foreign key
 * @param title display title
 * @param version optimistic-lock version; null before insertion
 */
@Table("account_profiles")
public record AccountProfile(@Id String username, String title, @Version Long version) {
    /**
     * Creates an editable copy retaining identity and optimistic-lock version.
     * @param title replacement display title
     * @return unsaved profile
     */
    public AccountProfile withTitle(String title) { return new AccountProfile(username, title, version); }
}
