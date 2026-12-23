package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.TicketFilter;
import com.helpdesk.ai.dto.request.AssignTicketRequest;
import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.request.UpdateTicketStatusRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.TicketHistoryResponse;
import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.entity.SupportAgent;
import com.helpdesk.ai.entity.Ticket;
import com.helpdesk.ai.entity.TicketHistory;
import com.helpdesk.ai.enums.TicketSortBy;
import com.helpdesk.ai.exception.BadRequestException;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.mapper.TicketMapper;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.SupportAgentRepository;
import com.helpdesk.ai.repository.TicketHistoryRepository;
import com.helpdesk.ai.repository.TicketRepository;
import com.helpdesk.ai.service.TicketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/**
 * Default {@link TicketService} implementation. Handles ticket creation, lookup and assignment.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements TicketService {
    private final TicketRepository ticketRepository;
    private final CustomerRepository customerRepository;
    private final SupportAgentRepository supportAgentRepository;
    private final TicketHistoryRepository ticketHistoryRepository;
    private final TicketMapper mapper;

    /**
     * Creates a ticket for an existing customer and records a "created" history entry.
     *
     * @throws ResourceNotFoundException if the customer does not exist
     */
    @Override
    @Transactional
    public TicketResponse createTicket(CreateTicketRequest request) {
        log.info("Creating ticket. customer_id: {}", request.customerId());
        final Customer customer = this.customerRepository.findById(request.customerId())
                .orElseThrow(() -> {
                    log.warn("Customer is not present. customer_id: {}", request.customerId());
                    return new ResourceNotFoundException("Customer not exist with id " + request.customerId());
                });
        Ticket ticket = new Ticket(customer, request.subject(), request.description());
        //Here save() method will not work. In save() SQL execution may be delayed but saveAndFlush() immediately flushed pending changes.
        //Here using saveAndFlush(), we ensure that pending ticket changes are synchronized with the database before creating its audit history
//        final Ticket savedTicket = this.ticketRepository.save(ticket);
        final Ticket savedTicket = this.ticketRepository.saveAndFlush(ticket);
        ticketHistoryRepository.save(TicketHistory.created(savedTicket));
        log.debug("Ticket history saved. ticket_id: {}, event_type: CREATED", savedTicket.getId());
        log.info("Ticket created. ticket_id: {}", savedTicket.getId());
        return mapper.toResponse(savedTicket);
    }

    /**
     * Returns a ticket by its id.
     *
     * @throws ResourceNotFoundException if the ticket does not exist
     */
    @Override
    @Transactional(readOnly = true)
    public TicketResponse getTicketById(UUID ticketId) {
        log.debug("Fetching ticket. ticket_id: {}", ticketId);
        final Ticket ticket = this.ticketRepository.findById(ticketId)
                .orElseThrow(() -> {
                    log.warn("Ticket is not present. ticket_id: {}", ticketId);
                    return new ResourceNotFoundException("Ticket not present.");
                });
        final TicketResponse response = this.mapper.toResponse(ticket);
        return response;
    }

    /**
     * Assigns a ticket to an active support agent and records the change in history.
     * If the ticket is already assigned to that agent, nothing changes.
     *
     * @throws ResourceNotFoundException if the agent or ticket does not exist
     * @throws BadRequestException       if the agent is not active
     */
    @Override
    public TicketResponse assignTicket(UUID ticketId, AssignTicketRequest assignTicketRequest) {
        log.info("Assigning ticket. ticket_id: {}, agent_id: {}", ticketId, assignTicketRequest.agentId());
        SupportAgent supportAgent = this.supportAgentRepository.findById(assignTicketRequest.agentId())
                .orElseThrow(() -> {
                    log.warn("Support agent is not present. agent_id: {}", assignTicketRequest.agentId());
                    return new ResourceNotFoundException("Support agent does not exist with id " + assignTicketRequest.agentId());
                });
        if(!supportAgent.isActive()){
            log.warn("Support agent is not active. agent_id: {}", assignTicketRequest.agentId());
            throw new BadRequestException("Support agent is not active with id " + assignTicketRequest.agentId());
        }
        final Ticket ticket = findTicket(ticketId);
        UUID previousAgentId = getAssignedAgentId(ticket);
        if(Objects.equals(previousAgentId,supportAgent.getId())){
            log.info("Ticket already assigned to agent. ticket_id: {}, agent_id: {}", ticketId, supportAgent.getId());
            return mapper.toResponse(ticket);
        }
        ticket.assignTo(supportAgent);
        ticketRepository.flush();
        ticketHistoryRepository.save(TicketHistory.assignmentChanged(ticket,previousAgentId,supportAgent.getId()));
        log.debug("Ticket history saved. ticket_id: {}, event_type: ASSIGNMENT_CHANGED", ticketId);
        log.info("Ticket assigned. ticket_id: {}, previous_agent_id: {}, agent_id: {}", ticketId, previousAgentId, supportAgent.getId());
        return mapper.toResponse(ticket);
    }

    /** Returns the assigned agent id, or {@code null} if the ticket is unassigned. */
    private UUID getAssignedAgentId(Ticket ticket){
        return ticket.getAssignedAgent() == null ? null:ticket.getAssignedAgent().getId();
    }

    /** Finds a ticket or throws {@link ResourceNotFoundException}. */
    private Ticket findTicket(UUID ticketId){
        return this.ticketRepository.findById(ticketId)
                .orElseThrow(() -> {
                    log.warn("Ticket is not present. ticket_id: {}", ticketId);
                    return new ResourceNotFoundException("Ticket not found with ID: " + ticketId);
                });
    }

    @Override
    public TicketResponse updateTicketStatus(UUID ticketId, UpdateTicketStatusRequest request) {
        log.warn("Operation not implemented, returning null. operation: updateTicketStatus, ticket_id: {}", ticketId);
        return null;
    }

    @Override
    public PageResponse<TicketHistoryResponse> getTicketHistory(UUID ticketId, int page, int size) {
        log.warn("Operation not implemented, returning null. operation: getTicketHistory, ticket_id: {}", ticketId);
        return null;
    }

    @Override
    public PageResponse<TicketResponse> searchTickets(TicketFilter filter, int page, int size, TicketSortBy sortBy, Sort.Direction direction) {
        log.warn("Operation not implemented, returning null. operation: searchTickets, page: {}, size: {}", page, size);
        return null;
    }
}
