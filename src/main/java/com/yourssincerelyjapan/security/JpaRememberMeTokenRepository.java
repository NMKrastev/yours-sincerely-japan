package com.yourssincerelyjapan.security;

import com.yourssincerelyjapan.model.entity.RememberMeToken;
import com.yourssincerelyjapan.repository.RememberMeTokenRepository;
import org.springframework.security.web.authentication.rememberme.PersistentRememberMeToken;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * Stores "keep me signed in" tokens with JPA, so the table is created and validated like every other one.
 */
@Component
public class JpaRememberMeTokenRepository implements PersistentTokenRepository {

    private final RememberMeTokenRepository repository;

    public JpaRememberMeTokenRepository(RememberMeTokenRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void createNewToken(PersistentRememberMeToken token) {
        this.repository.save(new RememberMeToken(token.getSeries(), token.getUsername(), token.getTokenValue(),
                toLocal(token.getDate())));
    }

    @Override
    @Transactional
    public void updateToken(String series, String tokenValue, Date lastUsed) {
        this.repository.findById(series).ifPresent(token -> {
            token.setToken(tokenValue);
            token.setLastUsed(toLocal(lastUsed));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public PersistentRememberMeToken getTokenForSeries(String seriesId) {
        return this.repository.findById(seriesId)
                .map(t -> new PersistentRememberMeToken(t.getUsername(), t.getSeries(), t.getToken(),
                        Date.from(t.getLastUsed().atZone(ZoneId.systemDefault()).toInstant())))
                .orElse(null);
    }

    @Override
    @Transactional
    public void removeUserTokens(String username) {
        this.repository.deleteByUsername(username);
    }

    private static LocalDateTime toLocal(Date date) {
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }
}
