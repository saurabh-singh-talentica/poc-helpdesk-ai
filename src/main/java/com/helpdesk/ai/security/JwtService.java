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

    /**
     * Generates a signed HS256 JWT access token ({@code header.payload.signature}) for the given user.
     *
     * <p>The payload includes standard and application claims:
     * <ul>
     *   <li>{@code sub} - user email</li>
     *   <li>{@code uid} - user UUID</li>
     *   <li>{@code role} - user role name (e.g. {@code CUSTOMER}, {@code AGENT}, {@code ADMIN})</li>
     *   <li>{@code mustChangePassword} - whether this login is restricted to account management</li>
     *   <li>{@code iss} - configured token issuer</li>
     *   <li>{@code jti} - unique token ID used for logout revocation</li>
     *   <li>{@code iat} / {@code exp} - issued-at and expiration timestamps (epoch seconds)</li>
     * </ul>
     *
     * @param user the authenticated user to issue the token for
     * @return compact Base64URL-encoded JWT access token string
     * @throws IllegalStateException if HMAC-SHA256 signing fails
     */
    public String generateAccessToken(AppUser user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.accessTokenExpirationSeconds());

        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", user.getEmail());
        payload.put("uid", user.getId().toString());
        payload.put("role", user.getRole().name());
        payload.put("mustChangePassword", user.isMustChangePassword());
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
     * Checks whether the application can trust the information in a login token (JWT).
     *
     * <p>For example, when Arya asks to see her account, her request carries a token.
     * This method checks the token's format, verifies that its contents have not changed
     * since signing, and checks who issued it and when it expires.
     *
     * <p>The details inside a token are called claims. If a check fails, the caller
     * receives no claims. If the checks pass, {@link JwtAuthenticationFilter} still
     * checks whether the token was cancelled, for example when Arya logged out.
     *
     * @param token the access token without the leading {@code Bearer } label
     * @return the user and token details if all checks pass, or an empty result otherwise
     */
    public Optional<JwtClaims> parseAndValidate(String token) {
        // Check whether the request supplied any token text.
        if (token == null || token.isBlank()) {
            // Without a token, there is no identity to verify.
            return Optional.empty();
        }
        // A period separates the three parts of a JWT: header, contents, and signature.
        String[] parts = token.split("\\.");
        // Check that all three parts are available in the expected format.
        if (parts.length != 3) {
            // Stop because the token does not have the expected structure.
            return Optional.empty();
        }

        // Handle unreadable or unexpected values together at the end of the method.
        try {
            // Read the header to learn how the token says it was signed.
            Map<String, Object> header = decodeJson(parts[0]);
            // This application accepts only the signing method named HS256.
            if (!"HS256".equals(header.get("alg"))) {
                // Reject any other signing method, including a missing one.
                return Optional.empty();
            }

            // Use the application's secret key to calculate the signature these contents should have.
            byte[] expectedSig = sign(parts[0] + "." + parts[1]);
            // Read the signature supplied with the token in a form we can compare.
            byte[] providedSig = URL_DECODER.decode(parts[2]);
            // Check whether the two signatures differ.
            if (!MessageDigest.isEqual(expectedSig, providedSig)) {
                // A mismatch means we cannot trust the information in this token.
                return Optional.empty();
            }

            // Now that the signature matches, read the details in the middle part of the token.
            Map<String, Object> payload = decodeJson(parts[1]);
            // The issuer identifies the service that created the token.
            String issuer = asString(payload.get("iss"));
            // Compare the issuer with the one this application expects.
            if (!properties.issuer().equals(issuer)) {
                // Reject a token with an unknown or missing issuer.
                return Optional.empty();
            }

            // The expiration time is stored as seconds since January 1, 1970, at midnight UTC.
            long exp = asLong(payload.get("exp"));
            // Convert that number to a point in time that Java can compare with the clock.
            Instant expiresAt = Instant.ofEpochSecond(exp);
            // Check whether the current time has passed the token's expiration time.
            if (Instant.now().isAfter(expiresAt)) {
                // An expired token can no longer identify the caller.
                return Optional.empty();
            }

            // The subject is the email the application uses to find the account.
            String email = asString(payload.get("sub"));
            // The user ID identifies the account across different logins.
            String uid = asString(payload.get("uid"));
            // The role describes the user's access level when the token was issued.
            String roleStr = asString(payload.get("role"));
            // Older tokens cannot prove that the user signed in with a permanent password.
            if (!(payload.get("mustChangePassword") instanceof Boolean mustChangePassword)) {
                return Optional.empty();
            }
            // The token ID identifies this particular token so logout can cancel it.
            String jti = asString(payload.get("jti"));
            // Check whether any required detail is missing or was not supplied as text.
            if (email == null || uid == null || roleStr == null || jti == null) {
                // Do not pass incomplete account or token details to the caller.
                return Optional.empty();
            }

            // Collect the verified details in a single result for the caller.
            return Optional.of(new JwtClaims(
                    // Convert the account ID from text to the identifier format used by Java.
                    UUID.fromString(uid),
                    // Pass along the email that identifies the caller.
                    email,
                    // Match the role name to one of the roles defined by the application.
                    UserRole.valueOf(roleStr),
                    mustChangePassword,
                    // Include the token ID for the separate logout check.
                    jti,
                    // Include the time after which this token can no longer be used.
                    expiresAt
            ));
        // An unreadable token, an invalid account ID, or an unknown role can cause an error.
        } catch (Exception ex) {
            // Record only the kind of error so the token stays out of the logs.
            log.debug("JWT validation failed. reason: {}", ex.getClass().getSimpleName());
            // Return no user details when validation cannot finish.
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

    /**
     * Calculates the JWT signature using the application's secret key and HMAC-SHA256 (HS256).
     * The same key and input always produce the same signature.
     *
     * <p>When creating a JWT, the caller Base64URL-encodes the returned bytes and appends
     * them as the third part of the token. When validating a JWT, the caller repeats this
     * calculation on the first two parts and compares the result with the decoded third part.
     * This lets the application detect changes to the header or payload.
     *
     * @param data the Base64URL-encoded header and payload joined by a dot, as in {@code header.payload}
     * @return the 32 raw signature bytes before Base64URL encoding
     * @throws IllegalStateException if Java cannot initialize or calculate the signature
     */
    private byte[] sign(String data) {
        // Handle failures from both setting up the signing key and calculating the signature.
        try {
            // Ask Java for a message authentication code (MAC) calculator that uses HMAC-SHA256.
            Mac mac = Mac.getInstance(HMAC_ALG);
            // Wrap the existing secret bytes in a Java key object and give it to the calculator.
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            // Convert the input text to UTF-8 bytes, then compute and return the signature bytes.
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        // Catch any exception raised while preparing or using the calculator.
        } catch (Exception ex) {
            // Explain which operation failed and keep the original exception for debugging.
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
            boolean mustChangePassword,
            String jti,
            Instant expiresAt
    ) {}
}
