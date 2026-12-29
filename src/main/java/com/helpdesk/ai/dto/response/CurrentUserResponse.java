package com.helpdesk.ai.dto.response;

import com.helpdesk.ai.enums.UserRole;

import java.util.UUID;

/** Summary of the currently authenticated user. */
public record CurrentUserResponse(
        UUID userId,
        String email,
        UserRole role,
        boolean mustChangePassword
) {}
