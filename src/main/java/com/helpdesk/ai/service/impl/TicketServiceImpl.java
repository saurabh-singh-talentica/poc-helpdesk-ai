package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.config.CacheNames;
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
import com.helpdesk.ai.enums.TicketStatus;
import com.helpdesk.ai.exception.BadRequestException;
import com.helpdesk.ai.exception.ConflictException;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.mapper.TicketHistoryMapper;
import com.helpdesk.ai.mapper.TicketMapper;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.SupportAgentRepository;
import com.helpdesk.ai.repository.TicketHistoryRepository;
import com.helpdesk.ai.repository.TicketRepository;
import com.helpdesk.ai.security.CurrentUserService;
import com.helpdesk.ai.service.TicketService;
import com.helpdesk.ai.utils.PaginationUtils;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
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
    private final TicketHistoryMapper ticketHistoryMapper;
    private final CurrentUserService currentUserService;

    /**
     * Creates a ticket for an existing customer and records a "created" history entry.
     *
     * @throws ResourceNotFoundException if the customer does not exist
     */
    @Override
    @Transactional
    public TicketResponse createTicket(CreateTicketRequest request) {
        log.info("Creating ticket. customer_id: {}", request.customerId());
        final Customer customer = currentUserService.resolveCustomerForTicketCreation(request.customerId())
                .orElseGet(() -> {
                    if (request.customerId() == null) {
                        throw new BadRequestException("Customer Id is required");
                    }
                    return this.customerRepository.findById(request.customerId())
                            .orElseThrow(() -> {
                                log.warn("Customer is not present. customer_id: {}", request.customerId());
                                return new ResourceNotFoundException("Customer not exist with id " + request.customerId());
                            });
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
    @Cacheable(cacheNames = CacheNames.TICKET_BY_ID,key = "#p0.toString()") // #p0(SpEL) expression that refers to the first method parameter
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
    @CacheEvict(
            cacheNames = CacheNames.TICKET_BY_ID,
            key = "#p0.toString()"
    )
    @Transactional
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

    /**
     * Changes the status of a ticket and records the change in the ticket history.
     *
     * <p>The change and its history row are saved in one transaction. If the new status is the
     * same as the current one, nothing is changed.
     *
     * @param ticketId id of the ticket to update
     * @param request  new status, expected version and required remarks
     * @return the updated ticket
     * @throws ResourceNotFoundException if the ticket does not exist
     * @throws ConflictException         if the version is old, or the status change is not allowed
     */
    @Override
    @CacheEvict(
            cacheNames = CacheNames.TICKET_BY_ID,
            key = "#p0.toString()"
    )
    // Run everything in one transaction so the ticket and its history are saved together.
    @Transactional
    public TicketResponse updateTicketStatus(UUID ticketId, UpdateTicketStatusRequest request) {
        // Log the start so we can trace this request.
        log.info("Started update ticket status method. ticket_id :{}",ticketId);
        // Load the ticket, or fail with "not found".
        final Ticket ticket = findTicket(ticketId);
        // Stop if someone else changed the ticket after the client read it.
        validateVersion(ticket,request.version());
        // Remember the old status for the history record.
        TicketStatus previousStatus = ticket.getStatus();
        // If the status is already the requested one, there is nothing to do.
        if (previousStatus == request.status()){
            // Return the ticket as it is.
            return mapper.toResponse(ticket);
        }
        // Apply the new status; the ticket checks that the change is allowed.
        ticket.changeStatus(request.status());
        // Write the change to the database now so the version number is updated.
        ticketRepository.flush();
        // Keep the explanation with this transition, even when the status changes again.
        ticketHistoryRepository.save(TicketHistory.statusChanged(ticket, previousStatus, request.remarks()));
        // Log the change so we can find it later.
        log.info("Ticket status changed. ticket_id:{}, from: {}, to: {}",ticketId,previousStatus,request.status());
        // Return the updated ticket.
        return mapper.toResponse(ticket);
    }

    /**
     * Checks that the client saw the latest version of the ticket (optimistic locking).
     *
     * @param ticket          the ticket loaded from the database
     * @param expectedVersion the version sent by the client
     * @throws ConflictException if the versions are different
     */
    private void validateVersion(Ticket ticket, @NotNull(message = "Version is required") @PositiveOrZero Long expectedVersion) {
        // Different versions mean the ticket was changed by someone else.
        if(!Objects.equals(ticket.getVersion(),expectedVersion)){
            // Reject the request and ask the client to refresh.
            throw new ConflictException("Ticket was modified by  another request. Refresh the ticket and try again");
        }
    }

    /**
     * Returns the history of a ticket, one page at a time, oldest event first.
     *
     * @param ticketId id of the ticket
     * @param page     page number, starting from 0
     * @param size     items per page, 1 to 100
     * @return a page of history events
     * @throws ResourceNotFoundException if the ticket does not exist
     * @throws BadRequestException       if page or size is out of range
     */
    // Read-only transaction because this method only reads data.
    @Transactional(readOnly = true)
    @Override
    public PageResponse<TicketHistoryResponse> getTicketHistory(UUID ticketId, int page, int size) {
        // Load the ticket or fail with 404, and enforce ownership for CUSTOMER callers.
        final Ticket ticket = findTicket(ticketId);
        currentUserService.assertCanAccessTicket(ticket);
        // Check page and size, and sort by ticket version so events are in time order.
        Pageable pageable = PaginationUtils.create(page, size, Sort.by("ticketVersion").ascending());
        // Read one page of history, convert each row to a response, and wrap it in a page response.
        return PageResponse.from(ticketHistoryRepository
                        .findAllByTicketId(ticketId, pageable)
                        .map(ticketHistoryMapper::toResponse));
    }

    @Override
    public PageResponse<TicketResponse> searchTickets(TicketFilter filter, int page, int size, TicketSortBy sortBy, Sort.Direction direction) {
        return null;
    }

//    @Override
//    @Transactional(readOnly = true)
//    public PageResponse<TicketResponse> searchTickets(
//            TicketFilter filter,
//            int page,
//            int size,
//            TicketSortBy sortBy,
//            Sort.Direction direction) {
//
//        if (filter.keyword() != null
//                && filter.keyword().length() > 200) {
//
//            throw new BadRequestException(
//                    "Search keyword cannot exceed 200 characters"
//            );
//        }
//
//        Sort sort = Sort
//                .by(direction, sortBy.getField())
//                .and(Sort.by(direction, "id"));
//
//        Pageable pageable =
//                PaginationUtils.create(page, size, sort);
//
//        return PageResponse.from(
//                ticketRepository.findAll(
//                        TicketSpecification.withFilters(filter),
//                        pageable
//                ).map(mapper::toResponse)
//        );
//    }


}
