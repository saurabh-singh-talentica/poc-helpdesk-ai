package com.helpdesk.ai.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Stores revoked JWT token IDs ({@code jti}) in Redis until their natural expiration
 * so logged-out tokens are rejected immediately.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private static final String KEY_PREFIX = "helpdesk:revoked_token:";

    private final StringRedisTemplate redisTemplate;

    /**
     * Records that a specific access token should no longer be accepted.
     * The application calls this when a user logs out or changes their password.
     *
     * <p>Redis stores only the token ID and a marker. For example, if the user
     * logs out 20 minutes before the token expires, Redis keeps the marker for
     * those 20 minutes. An expired token needs no marker.
     *
     * <p>If Redis cannot save the marker, this method logs a warning and returns.
     *
     * @param jti the unique ID of the token used for this request
     * @param expiresAt the time when the token expires on its own
     */
    public void revoke(String jti, Instant expiresAt) {
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + jti, "1", ttl);
            log.info("JWT token revoked. token_id: {}", jti);
        } catch (Exception ex) {
            log.warn("Could not store revoked token in Redis. token_id: {}", jti);
        }
    }

    /**
     * Checks whether Redis lists this token as cancelled.
     * The JWT filter calls this after checking the token's signature and expiration.
     *
     * <p>This method only reads Redis. For example, if a user logs out and then
     * sends the same token again, this method looks for the marker saved by
     * {@link #revoke(String, Instant)}. A different login has its own token ID.
     *
     * @param jti the unique ID of the token, not the user's account ID
     * @return {@code true} if Redis confirms the marker exists, or {@code false}
     *         if the marker is absent or the lookup fails. A failed lookup allows
     *         an otherwise valid token to pass this check.
     */
    public boolean isRevoked(String jti) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + jti));
        } catch (Exception ex) {
            log.warn("Could not check token revocation in Redis; allowing validation to proceed.");
            return false;
        }
    }
}
