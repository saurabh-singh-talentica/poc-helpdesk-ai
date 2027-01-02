package com.helpdesk.ai.dto.response;

import com.helpdesk.ai.enums.TicketEventType;
import com.helpdesk.ai.enums.TicketStatus;

import java.time.Instant;
import java.util.UUID;

public record TicketHistoryResponse(

        UUID id,
        UUID ticketId,
        TicketEventType eventType,
        TicketStatus previousStatus,
        TicketStatus newStatus,
        String remarks,
        UUID previousAgentId,
        UUID newAgentId,
        Long ticketVersion,
        Instant occurredAt

) {}
