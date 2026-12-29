package com.helpdesk.ai.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Externalized JWT signing and expiration settings under {@code app.jwt.*}. */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String secret,
        long accessTokenExpirationSeconds,
        String issuer
) {}
