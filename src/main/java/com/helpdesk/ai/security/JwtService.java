package com.helpdesk.ai.security;

import com.helpdesk.ai.entity.AppUser;
import com.helpdesk.ai.enums.UserRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Generates and verifies standard RFC 7519 HS256 JWT access tokens using HMAC-SHA256
 * and Spring Boot 4's native Jackson 3 {@link ObjectMapper}.
 */
@Slf4j
@Service
public class JwtService {

    private static final String HMAC_ALG = "HmacSHA256";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final JwtProperties properties;
    private final ObjectMapper objectMapper;
    private final byte[] secretBytes;

    public JwtService(JwtProperties properties, ObjectMapper objectMapper) {
        if (properties.secret() == null || properties.secret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes for HS256.");
        }
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.secretBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
    }

    /** Generates a signed HS256 JWT access token for the given user. */
    public String generateAccessToken(AppUser user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.accessTokenExpirationSeconds());

        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", user.getEmail());
        payload.put("uid", user.getId().toString());
        payload.put("role", user.getRole().name());
        payload.put("iss", properties.issuer());
        payload.put("jti", UUID.randomUUID().toString());
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        String encodedHeader = encodeJson(header);
        String encodedPayload = encodeJson(payload);
        String signingInput = encodedHeader + "." + encodedPayload;
        String signature = URL_ENCODER.encodeToString(sign(signingInput));
        return signingInput + "." + signature;
    }

    /**
     * Verifies the token's structure, HS256 signature, issuer, and expiration.
     *
     * @return parsed {@link JwtClaims} if valid, or {@link Optional#empty()} if invalid/expired
     */
    public Optional<JwtClaims> parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }

        try {
            Map<String, Object> header = decodeJson(parts[0]);
            if (!"HS256".equals(header.get("alg"))) {
                return Optional.empty();
            }

            byte[] expectedSig = sign(parts[0] + "." + parts[1]);
            byte[] providedSig = URL_DECODER.decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSig, providedSig)) {
                return Optional.empty();
            }

            Map<String, Object> payload = decodeJson(parts[1]);
            String issuer = asString(payload.get("iss"));
            if (!properties.issuer().equals(issuer)) {
                return Optional.empty();
            }

            long exp = asLong(payload.get("exp"));
            Instant expiresAt = Instant.ofEpochSecond(exp);
            if (Instant.now().isAfter(expiresAt)) {
                return Optional.empty();
            }

            String email = asString(payload.get("sub"));
            String uid = asString(payload.get("uid"));
            String roleStr = asString(payload.get("role"));
            String jti = asString(payload.get("jti"));
            if (email == null || uid == null || roleStr == null || jti == null) {
                return Optional.empty();
            }

            return Optional.of(new JwtClaims(
                    UUID.fromString(uid),
                    email,
                    UserRole.valueOf(roleStr),
                    jti,
                    expiresAt
            ));
        } catch (Exception ex) {
            log.debug("JWT validation failed. reason: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    public long getAccessTokenExpirationSeconds() {
        return properties.accessTokenExpirationSeconds();
    }

    private String encodeJson(Map<String, Object> map) {
        byte[] json = objectMapper.writeValueAsBytes(map);
        return URL_ENCODER.encodeToString(json);
    }

    private Map<String, Object> decodeJson(String base64Url) {
        byte[] bytes = URL_DECODER.decode(base64Url);
        return objectMapper.readValue(bytes, MAP_TYPE);
    }

    private byte[] sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign JWT with HmacSHA256", ex);
        }
    }

    private static String asString(Object value) {
        return value instanceof String s ? s : null;
    }

    private static long asLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        throw new IllegalArgumentException("Expected numeric claim");
    }

    /** Verified claims extracted from an access token. */
    public record JwtClaims(
            UUID userId,
            String email,
            UserRole role,
            String jti,
            Instant expiresAt
    ) {}
}
