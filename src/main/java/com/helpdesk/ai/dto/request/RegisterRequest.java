package com.helpdesk.ai.dto.request;

import com.helpdesk.ai.enums.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Unified registration request for {@code CUSTOMER} (public) and {@code AGENT} (ADMIN only).
 * If {@code role} is omitted, it defaults to {@link UserRole#CUSTOMER}.
 */
public record RegisterRequest(

        @NotBlank(message = "First name is required")
        @Size(max = 60, message = "First name cannot exceed 60 characters")
        String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 60, message = "Last name cannot exceed 60 characters")
        String lastName,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email address")
        @Size(max = 255)
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
        String password,

        @Size(max = 150, message = "Location cannot exceed 150 characters")
        String location,

        UserRole role
) {}
