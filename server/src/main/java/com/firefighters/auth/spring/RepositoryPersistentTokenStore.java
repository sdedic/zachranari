package com.firefighters.auth.spring;

import com.firefighters.dao.auth.PersistentLogin;
import com.firefighters.dao.auth.PersistentLoginRepository;

import java.util.Date;
import org.springframework.security.web.authentication.rememberme.PersistentRememberMeToken;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RepositoryPersistentTokenStore implements PersistentTokenRepository {
    private final PersistentLoginRepository tokens;

    public RepositoryPersistentTokenStore(PersistentLoginRepository tokens) {
        this.tokens = tokens;
    }

    @Override
    @Transactional
    public void createNewToken(PersistentRememberMeToken token) {
        tokens.save(new PersistentLogin(token.getSeries(), token.getUsername(), token.getTokenValue(), token.getDate().toInstant(), null));
    }

    @Override
    @Transactional
    public void updateToken(String series, String tokenValue, Date lastUsed) {
        // Serialize rotations of the same series before reading its version.
        tokens.findBySeries(series).ifPresent(token -> tokens.save(token.rotate(tokenValue, lastUsed.toInstant())));
    }

    @Override
    @Transactional(readOnly = true)
    public PersistentRememberMeToken getTokenForSeries(String series) {
        return tokens.findById(series)
            .map(token -> new PersistentRememberMeToken(token.username(), token.series(), token.token(), Date.from(token.lastUsed())))
            .orElse(null);
    }

    @Override
    @Transactional
    public void removeUserTokens(String username) {
        tokens.deleteByUsername(username);
    }
}
