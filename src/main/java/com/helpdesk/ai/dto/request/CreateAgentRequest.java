package com.helpdesk.ai.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to create a support agent.
 * If {@code password} is omitted, a temporary password is assigned with {@code mustChangePassword = true}.
 */
public record CreateAgentRequest(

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

        @Size(max = 150, message = "Location cannot exceed 150 characters")
        String location,

        @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
        String password

) {}
