package com.helpdesk.ai.security;

import com.helpdesk.ai.entity.AppUser;
import com.helpdesk.ai.enums.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-bytes-length!!";

    @Test
    void generateAndValidateToken_roundTripSucceeds() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET, 3600, "poc-helpdesk-ai"), new ObjectMapper());
        AppUser user = new AppUser("agent@example.com", "hashed", UserRole.AGENT, true, false);
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);

        String token = jwtService.generateAccessToken(user);
        var claimsOpt = jwtService.parseAndValidate(token);

        assertTrue(claimsOpt.isPresent());
        assertEquals(userId, claimsOpt.get().userId());
        assertEquals("agent@example.com", claimsOpt.get().email());
        assertEquals(UserRole.AGENT, claimsOpt.get().role());
        assertNotNull(claimsOpt.get().jti());
    }

    @Test
    void parseAndValidate_tamperedTokenRejected() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET, 3600, "poc-helpdesk-ai"), new ObjectMapper());
        AppUser user = new AppUser("customer@example.com", "hashed", UserRole.CUSTOMER, true, false);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());

        String token = jwtService.generateAccessToken(user);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertTrue(jwtService.parseAndValidate(tampered).isEmpty());
    }

    @Test
    void parseAndValidate_expiredTokenRejected() {
        JwtService jwtService = new JwtService(new JwtProperties(SECRET, -10, "poc-helpdesk-ai"), new ObjectMapper());
        AppUser user = new AppUser("admin@helpdesk.local", "hashed", UserRole.ADMIN, true, false);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());

        String token = jwtService.generateAccessToken(user);

        assertTrue(jwtService.parseAndValidate(token).isEmpty());
    }
}
