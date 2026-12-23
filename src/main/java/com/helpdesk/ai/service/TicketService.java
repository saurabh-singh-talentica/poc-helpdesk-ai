package com.helpdesk.ai.service;

import com.helpdesk.ai.dto.TicketFilter;
import com.helpdesk.ai.dto.request.AssignTicketRequest;
import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.request.UpdateTicketStatusRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.TicketHistoryResponse;
import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.enums.TicketSortBy;
import org.springframework.data.domain.Sort;

import java.util.UUID;

/**
 * Principle applied
 *
 * Dependency Inversion(SOLID) :- High level client depend on an abstraction
 * Abstraction(OOP): Business implemention is hidden behind the interface.
 * Polymorphism(OOP): Different implementation can satisfy the same contract.
 * Loose Coupling: The implementation can evolve without unnecessarily changing the controller.
 */
public interface TicketService {
    /** Creates a new ticket for a customer. */
    TicketResponse createTicket(CreateTicketRequest request);
    /** Returns the ticket with the given id. */
    TicketResponse getTicketById(UUID ticketId);
    /** Assigns the ticket to an active support agent. */
    TicketResponse assignTicket(UUID ticketId, AssignTicketRequest request);
    /** Changes the status of a ticket. */
    TicketResponse updateTicketStatus(UUID ticketId, UpdateTicketStatusRequest request);
    /** Returns a page of the ticket's history events. */
    PageResponse<TicketHistoryResponse> getTicketHistory(UUID ticketId,int page,int size);
    /** Searches tickets by filter with paging and sorting. */
    PageResponse<TicketResponse> searchTickets(TicketFilter filter, int page, int size, TicketSortBy sortBy, Sort.Direction direction);

}
