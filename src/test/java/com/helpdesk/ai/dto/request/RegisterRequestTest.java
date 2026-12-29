package com.helpdesk.ai.dto.request;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RegisterRequestTest {
    @Test
    void rejectsMissingRole() {
        var request = new RegisterRequest("Asha", "Rao", "asha@example.com", "password123", "Mumbai", null);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var violations = factory.getValidator().validate(request);
            assertEquals(1, violations.size());
            var violation = violations.iterator().next();
            assertEquals("role", violation.getPropertyPath().toString());
            assertEquals("Role is required", violation.getMessage());
        }
    }
}
