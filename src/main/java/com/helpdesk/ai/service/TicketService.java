package com.helpdesk.ai.service;

import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.response.TicketResponse;

import java.util.UUID;

public interface TicketService {
    TicketResponse createTicket(CreateTicketRequest request);
    TicketResponse getTicketById(UUID ticketId);
}
