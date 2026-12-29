package com.stack.ecom.entity;

import jakarta.persistence.*;

import java.time.Duration;
import java.time.Instant;

/** One signed-in browser. Deleting the row signs it out. */
@Entity
@Table(name = "user_sessions", indexes = {
    @Index(name = "idx_session_user", columnList = "user_id"),
    @Index(name = "idx_session_expires", columnList = "expires_at")
})
public class UserSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** How often the refresh token was replaced. A token carries this number, so an old one is recognised. */
    @Column(nullable = false)
    private int refreshes;

    @Column(nullable = false)
    private Instant refreshedAt;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private Instant createdAt;

    protected UserSession() {
    }

    public UserSession(Long userId, Instant now, Duration lifetime) {
        this.userId = userId;
        this.createdAt = now;
        this.refreshedAt = now;
        this.expiresAt = now.plus(lifetime);
    }

    /** Staying active keeps the session alive, up to the maximum age. */
    public void refresh(Instant now, Duration lifetime, Duration maximumAge) {
        refreshes++;
        refreshedAt = now;
        Instant latest = createdAt.plus(maximumAge);
        Instant wanted = now.plus(lifetime);
        expiresAt = wanted.isBefore(latest) ? wanted : latest;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public int getRefreshes() { return refreshes; }
    public Instant getRefreshedAt() { return refreshedAt; }
    public void setRefreshedAt(Instant refreshedAt) { this.refreshedAt = refreshedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}
