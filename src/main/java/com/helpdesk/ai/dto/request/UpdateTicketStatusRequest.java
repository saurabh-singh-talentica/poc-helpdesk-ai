package com.helpdesk.ai.dto.request;

import com.helpdesk.ai.enums.TicketStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateTicketStatusRequest(

        @NotNull(message = "Status is required")
        TicketStatus status,

        @NotNull(message = "Version is required")
        @PositiveOrZero
        Long version,

        @NotBlank(message = "Remarks are required")
        String remarks

) {}
