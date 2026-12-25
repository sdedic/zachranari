package com.firefighters.auth.spring;

import com.firefighters.auth.dao.PersistentLogin;
import com.firefighters.auth.dao.PersistentLoginRepository;

import java.util.Date;
import org.springframework.security.web.authentication.rememberme.PersistentRememberMeToken;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spring Security remembered-token adapter backed by {@link PersistentLoginRepository}.
 * Rotations lock an existing series before updating; unknown series are not recreated.
 */
@Repository
public class RepositoryPersistentTokenStore implements PersistentTokenRepository {
    private final PersistentLoginRepository tokens;

    public RepositoryPersistentTokenStore(PersistentLoginRepository tokens) {
        this.tokens = tokens;
    }

    /**
     * {@inheritDoc}
     * Inserts a new series with no initial optimistic-lock version.
     */
    @Override
    @Transactional
    public void createNewToken(PersistentRememberMeToken token) {
        tokens.save(new PersistentLogin(token.getSeries(), token.getUsername(), token.getTokenValue(), token.getDate().toInstant(), null));
    }

    /**
     * {@inheritDoc}
     * Locks before reading the version and rotating; an absent series is a no-op.
     */
    @Override
    @Transactional
    public void updateToken(String series, String tokenValue, Date lastUsed) {
        // Serialize rotations of the same series before reading its version.
        tokens.findBySeries(series).ifPresent(token -> tokens.save(token.rotate(tokenValue, lastUsed.toInstant())));
    }

    /**
     * {@inheritDoc}
     * Returns null for an absent series; validity and secret comparison remain the remembered-login adapter's responsibility.
     */
    @Override
    @Transactional(readOnly = true)
    public PersistentRememberMeToken getTokenForSeries(String series) {
        return tokens.findById(series)
            .map(token -> new PersistentRememberMeToken(token.username(), token.series(), token.token(), Date.from(token.lastUsed())))
            .orElse(null);
    }

    /**
     * {@inheritDoc}
     * Revokes every series belonging to the supplied account.
     */
    @Override
    @Transactional
    public void removeUserTokens(String username) {
        tokens.deleteByUsername(username);
    }
}
