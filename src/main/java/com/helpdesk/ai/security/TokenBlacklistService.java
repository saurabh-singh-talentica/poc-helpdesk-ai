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

    /** Revokes a JWT token id until its expiration instant. */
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

    /** Checks whether the given JWT token id has been revoked. */
    public boolean isRevoked(String jti) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + jti));
        } catch (Exception ex) {
            log.warn("Could not check token revocation in Redis; allowing validation to proceed.");
            return false;
        }
    }
}
