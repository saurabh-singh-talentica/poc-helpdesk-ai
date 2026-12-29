package com.helpdesk.ai.dto.request;

import com.helpdesk.ai.enums.UserRole;
import com.helpdesk.ai.exception.InvalidUserRoleException;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.util.StdConverter;

/**
 * Unified registration request for {@code CUSTOMER} (public) and {@code AGENT} (ADMIN only).
 * The caller must specify a role.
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

        @NotBlank(message = "Location is required")
        @Size(max = 150, message = "Location cannot exceed 150 characters")
        String location,

        @NotNull(message = "Role is required")
        @JsonDeserialize(converter = RoleConverter.class)
        UserRole role
) {
    static final class RoleConverter extends StdConverter<String, UserRole> {
        @Override
        public UserRole convert(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            try {
                return UserRole.valueOf(value.strip());
            } catch (IllegalArgumentException ex) {
                throw new InvalidUserRoleException(ex);
            }
        }
    }
}
