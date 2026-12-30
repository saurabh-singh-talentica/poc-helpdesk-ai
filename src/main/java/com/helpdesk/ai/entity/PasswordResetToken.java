package com.helpdesk.ai.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Records one password reset request in {@code password_reset_tokens}.
 *
 * <p>A user who has forgotten their password can present a temporary token to
 * choose a new password. Keeping each request separate from {@link AppUser}
 * lets the service track its expiry and use without changing the user's
 * password when the request is made.
 *
 * <p>One account can have many reset requests. Each request belongs to exactly
 * one account through {@code user_id}. For example, requesting a reset twice
 * creates two rows with the same user ID and different token hashes.
 *
 * <p>The service hashes the submitted token to find the matching row. It
 * rejects expired or used tokens and saves the new password hash and the
 * token's used flag in the same transaction.
 */
@Entity
@Table(name = "password_reset_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PasswordResetToken {

    /** Identifies this request in the database. The user submits a separate reset token. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Account whose password this request can reset. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    /** SHA-256 hash of the raw token, stored as 64 hexadecimal characters. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    /** Deadline after which the service rejects this token, even if it is unused. */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Whether this token has already been used to reset the password. */
    @Column(name = "used", nullable = false)
    private boolean used;

    /** Time the application created this reset request. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Creates an unused reset request and records the current time.
     *
     * @param user account requesting the password reset
     * @param tokenHash hexadecimal SHA-256 hash computed by the caller
     * @param expiresAt expiry time chosen by the service, currently 15 minutes after issuance
     */
    public PasswordResetToken(AppUser user, String tokenHash, Instant expiresAt) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.used = false;
        this.createdAt = Instant.now();
    }

    /**
     * Checks the time limit independently of whether the token has been used.
     *
     * @return {@code true} if the current time is strictly after the expiry time
     */
    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    /**
     * Marks this request as used so the service can reject later attempts
     * with the same token. Other reset requests for this account are unchanged.
     */
    public void markUsed() {
        this.used = true;
    }
}
