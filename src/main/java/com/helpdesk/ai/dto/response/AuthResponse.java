package com.helpdesk.ai.dto.response;

import com.helpdesk.ai.enums.UserRole;

import java.util.UUID;

/**
 * Account details and login credentials. For admin-created accounts, registration
 * returns null accessToken and tokenType with expiresIn set to zero.
 */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UUID userId,
        String email,
        UserRole role,
        boolean mustChangePassword
) {}
