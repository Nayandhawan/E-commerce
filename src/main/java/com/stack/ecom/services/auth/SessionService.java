package com.stack.ecom.services.auth;

import com.stack.ecom.entity.UserSession;
import com.stack.ecom.repository.UserSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * Keeps people signed in with a refresh token that is replaced every time it is used.
 * The token is "session id.number of refreshes.signature", so nothing secret is stored in the database.
 */
@Service
public class SessionService {

    public static final Duration LIFETIME = Duration.ofDays(30);
    static final Duration MAXIMUM_AGE = Duration.ofDays(90);
    /** Two tabs, or a reply lost on a bad connection, can send the previous token again shortly after. */
    static final Duration GRACE = Duration.ofSeconds(60);

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);

    public record Refreshed(Long userId, Long sessionId, String refreshToken) {
    }

    private final UserSessionRepository sessions;
    private final SecretKeySpec key;

    public SessionService(UserSessionRepository sessions, @Value("${jwt.secret}") String secret) {
        this.sessions = sessions;
        // The prefix keeps these signatures apart from the ones on access tokens
        this.key = new SecretKeySpec(("refresh-token:" + secret).getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Transactional
    public Refreshed start(Long userId) {
        return result(sessions.save(new UserSession(userId, Instant.now(), LIFETIME)));
    }

    /** Empty if the token is not ours, has expired, or belongs to a session that has ended. */
    @Transactional
    public Optional<Refreshed> refresh(String token) {
        UserSession session = sessionOf(token).orElse(null);
        if (session == null) return Optional.empty();
        Instant now = Instant.now();
        if (session.getExpiresAt().isBefore(now)) {
            sessions.delete(session);
            return Optional.empty();
        }
        int number = Integer.parseInt(token.split("\\.")[1]);
        if (number == session.getRefreshes()) {
            session.refresh(now, LIFETIME, MAXIMUM_AGE);
            return Optional.of(result(session));
        }
        boolean justReplaced = number == session.getRefreshes() - 1 && session.getRefreshedAt().plus(GRACE).isAfter(now);
        if (justReplaced) return Optional.of(result(session));

        log.warn("An old refresh token of user {} was used again, so that session was ended", session.getUserId());
        sessions.delete(session);
        return Optional.empty();
    }

    @Transactional
    public void end(String token) {
        sessionOf(token).ifPresent(sessions::delete);
    }

    @Transactional
    public void endAll(Long userId) {
        sessions.deleteByUserId(userId);
    }

    @Transactional(readOnly = true)
    public boolean isActive(Long sessionId, Long userId) {
        return sessionId != null && sessions.existsByIdAndUserIdAndExpiresAtAfter(sessionId, userId, Instant.now());
    }

    @Transactional
    @Scheduled(initialDelay = 3_600_000, fixedDelay = 86_400_000)
    public void deleteExpired() {
        sessions.deleteExpired(Instant.now());
    }

    private Optional<UserSession> sessionOf(String token) {
        String[] parts = token == null ? new String[0] : token.split("\\.");
        if (parts.length != 3 || !MessageDigest.isEqual(bytes(sign(parts[0] + "." + parts[1])), bytes(parts[2]))) {
            return Optional.empty();
        }
        return sessions.lockById(Long.valueOf(parts[0]));
    }

    private Refreshed result(UserSession session) {
        String body = session.getId() + "." + session.getRefreshes();
        return new Refreshed(session.getUserId(), session.getId(), body + "." + sign(body));
    }

    private String sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(bytes(body)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
