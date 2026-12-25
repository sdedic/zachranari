package com.firefighters.auth.spring;

import com.firefighters.auth.Usernames;
import com.firefighters.auth.dao.AccountRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Loads canonical account identities for password login, remembered login, and session establishment.
 *
 * @see AccountPrincipal
 * @see Usernames
 */
@Service
public class AccountUserDetailsService implements UserDetailsService {
    private final AccountRepository accounts;

    public AccountUserDetailsService(AccountRepository accounts) { this.accounts = accounts; }

    /**
     * Loads a normalized account and its current confirmed/pending authorities.
     * @param username supplied account name, normalized before lookup
     * @return credential-bearing principal for the security infrastructure
     * @throws UsernameNotFoundException if the normalized account does not exist
     */
    @Override
    public UserDetails loadUserByUsername(String username) {
        return accounts.findById(Usernames.normalize(username))
            .map(AccountPrincipal::new)
            .orElseThrow(() -> new UsernameNotFoundException("Invalid username or password"));
    }
}
