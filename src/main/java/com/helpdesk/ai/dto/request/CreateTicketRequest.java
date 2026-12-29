package com.helpdesk.ai.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request payload to create a support ticket.
 * {@code customerId} may be omitted when called by an authenticated CUSTOMER
 * (it is resolved automatically from the authenticated user).
 */
public record CreateTicketRequest(

        UUID customerId,

        @NotBlank(message = "Subject is required")
        @Size(max = 200, message = "Subject cannot exceed 200 characters")
        String subject,

        @NotBlank(message = "Description is required")
        @Size(max = 5000, message = "Description cannot exceed 5000 characters")
        String description
) {}
