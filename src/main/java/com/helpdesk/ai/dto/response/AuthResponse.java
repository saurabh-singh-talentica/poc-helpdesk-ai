package com.helpdesk.ai.dto.response;

import com.helpdesk.ai.enums.UserRole;

import java.util.UUID;

/** JWT access token response returned on successful login or registration. */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UUID userId,
        String email,
        UserRole role,
        boolean mustChangePassword
) {}
