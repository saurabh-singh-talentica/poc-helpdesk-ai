package com.helpdesk.ai.controller;

import com.helpdesk.ai.dto.request.AssignTicketRequest;
import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.request.UpdateTicketStatusRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.TicketHistoryResponse;
import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.security.CurrentUserService;
import com.helpdesk.ai.security.TicketPermissions;
import com.helpdesk.ai.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

/** REST endpoints for tickets. */
@Tag(name = "Tickets", description = "Create, retrieve, assign, update status, and view audit history for support tickets")
@Slf4j
@RestController
@RequestMapping("/api/v1/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;
    private final CurrentUserService currentUserService;

    /** Creates a ticket. Returns 201 with the new ticket. */
    @Operation(summary = "Create a ticket", description = "Creates a new support ticket in OPEN status for an existing customer.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ticket created"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "404", description = "Customer not found")
    })
    @PostMapping
    @PreAuthorize(TicketPermissions.CREATE)
    public ResponseEntity<TicketResponse> createTicket(@Valid @RequestBody CreateTicketRequest request){
        log.info("Create ticket request received. customer_id: {}", request.customerId());
        TicketResponse ticketResponse = this.ticketService.createTicket(request);
        URI location = URI.create("/api/v1/tickets/" + ticketResponse.id());
        return ResponseEntity.created(location).body(ticketResponse);
    }

    /** Returns a ticket by id. */
    @Operation(summary = "Get ticket by ID", description = "Returns a ticket by UUID (served from Redis cache on cache hit).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket found"),
            @ApiResponse(responseCode = "404", description = "Ticket not found")
    })
    @GetMapping("/{ticketId}")
    @PreAuthorize(TicketPermissions.READ)
    public ResponseEntity<TicketResponse> getTicketById(@PathVariable("ticketId") UUID ticketId) {
        log.debug("Get ticket request received. ticket_id: {}", ticketId);
        TicketResponse response = this.ticketService.getTicketById(ticketId);
        // Enforce ownership even when the response was served from Redis cache.
        this.currentUserService.assertCanAccessTicket(ticketId, response.customerId());
        return ResponseEntity.ok(response);
    }
//    We are modifying only the assigned agent or ticket status, not replacing the entire ticket.
//
//    Therefore, PATCH is the appropriate HTTP method.
    @Operation(summary = "Assign ticket to an agent", description = "Assigns or reassigns an OPEN or IN_PROGRESS ticket to an active support agent.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket assigned"),
            @ApiResponse(responseCode = "400", description = "Validation error or inactive agent"),
            @ApiResponse(responseCode = "404", description = "Ticket or support agent not found"),
            @ApiResponse(responseCode = "409", description = "Ticket status does not allow assignment or version conflict")
    })
    @PatchMapping("/{ticketId}/assign")
    @PreAuthorize(TicketPermissions.ASSIGN)
    public ResponseEntity<TicketResponse> assignTicket(@PathVariable("ticketId") UUID ticketId, @Valid @RequestBody AssignTicketRequest request) {
        return ResponseEntity.ok(ticketService.assignTicket(ticketId, request));
    }

    /**
     * Changes the status of a ticket, for example OPEN to IN_PROGRESS.
     *
     * <p>Each status change records the supplied remarks in ticket history.
     *
     * @param ticketId id of the ticket to update
     * @param request  new status, expected version and required remarks
     * @return 200 with the updated ticket
     */
    @Operation(summary = "Update ticket status", description = "Supply the next status, current version and nonblank remarks. "
            + "Remarks are visible to everyone who can read the ticket history, including the customer.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket status updated"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "404", description = "Ticket not found"),
            @ApiResponse(responseCode = "409", description = "Invalid status transition, missing assigned agent, or version conflict")
    })
    @PatchMapping("/{ticketId}/status")
    @PreAuthorize(TicketPermissions.WRITE)
    public ResponseEntity<TicketResponse> updateTicketStatus(@PathVariable("ticketId") UUID ticketId, @Valid @RequestBody UpdateTicketStatusRequest request) {
        // Let the service apply the change and return the updated ticket with HTTP 200.
        return ResponseEntity.ok(ticketService.updateTicketStatus(ticketId, request));
    }

    /**
     * Returns the history (audit trail) of a ticket, one page at a time, oldest event first.
     *
     * @param ticketId id of the ticket
     * @param page     page number, starting from 0 (default 0)
     * @param size     number of items per page, 1 to 100 (default 10)
     * @return 200 with a page of history events
     */
    // GET is used because this call only reads data.
    @Operation(summary = "Get ticket audit history", description = "Returns a paginated audit trail of ticket events ordered by ticket version ascending.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket history returned"),
            @ApiResponse(responseCode = "400", description = "Invalid page or size parameter"),
            @ApiResponse(responseCode = "404", description = "Ticket not found")
    })
    @GetMapping("/{ticketId}/history")
    @PreAuthorize(TicketPermissions.READ)
    public ResponseEntity<PageResponse<TicketHistoryResponse>> getTicketHistory(@PathVariable("ticketId") UUID ticketId,
                                                                                @RequestParam(defaultValue = "0")int page,
                                                                                @RequestParam(defaultValue = "10")int size){
        // Ask the service for the requested page of history and return it with HTTP 200.
        return ResponseEntity.ok(this.ticketService.getTicketHistory(ticketId,page,size));
    }

//
//    @GetMapping
//    public ResponseEntity<PageResponse<TicketResponse>>
//    searchTickets(
//
//            @RequestParam(required = false)
//            TicketStatus status,
//
//            @RequestParam(required = false)
//            UUID customerId,
//
//            @RequestParam(required = false)
//            UUID agentId,
//
//            @RequestParam(required = false)
//            String keyword,
//
//            @RequestParam(defaultValue = "0")
//            int page,
//
//            @RequestParam(defaultValue = "10")
//            int size,
//
//            @RequestParam(defaultValue = "CREATED_AT")
//            TicketSortBy sortBy,
//
//            @RequestParam(defaultValue = "DESC")
//            Sort.Direction direction) {
//
//        TicketFilter filter = new TicketFilter(
//                status,
//                customerId,
//                agentId,
//                keyword
//        );
//
//        return ResponseEntity.ok(
//                ticketService.searchTickets(
//                        filter,
//                        page,
//                        size,
//                        sortBy,
//                        direction
//                )
//        );
//    }
}
