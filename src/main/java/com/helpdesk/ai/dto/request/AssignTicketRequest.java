package com.helpdesk.ai.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record AssignTicketRequest(

        @NotNull(message = "Agent ID is required")
        UUID agentId,

        @NotNull(message = "Version is required")
        @PositiveOrZero
        Long version

) {}