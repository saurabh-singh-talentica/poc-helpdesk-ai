package com.helpdesk.ai.dto;

import com.helpdesk.ai.enums.TicketStatus;
import java.util.UUID;

public record TicketFilter(

        TicketStatus status,
        UUID customerId,
        UUID agentId,
        String keyword

) {}
