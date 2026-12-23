package com.helpdesk.ai.dto.response;

import com.helpdesk.ai.enums.TicketStatus;

import java.time.Instant;
import java.util.UUID;

public record TicketResponse(
        UUID id,
        UUID customerId,
        String subject,
        String description,
        TicketStatus status,
        Instant createdAt,
        UUID assignedAgentId,
        Instant updatedAt,
        Long version

) {}