package com.firefighters.dao.profile;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

@Table("account_profiles")
public record AccountProfile(@Id String username, String title, @Version Long version) {
    public AccountProfile withTitle(String title) { return new AccountProfile(username, title, version); }
}
