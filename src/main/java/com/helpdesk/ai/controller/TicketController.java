package com.helpdesk.ai.controller;

import com.helpdesk.ai.dto.request.AssignTicketRequest;
import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.request.UpdateTicketStatusRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.TicketHistoryResponse;
import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.service.TicketService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

/** REST endpoints for tickets. */
@Slf4j
@RestController
@RequestMapping("/api/v1/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    /** Creates a ticket. Returns 201 with the new ticket. */
    @PostMapping
    public ResponseEntity<TicketResponse> createTicket(@Valid @RequestBody CreateTicketRequest request){
        log.info("Create ticket request received. customer_id: {}", request.customerId());
        TicketResponse ticketResponse = this.ticketService.createTicket(request);
        URI location = URI.create("/api/v1/tickets" + ticketResponse.id());
        return ResponseEntity.created(location).body(ticketResponse);
    }

    /** Returns a ticket by id. */
    @GetMapping("/{ticketId}")
    public ResponseEntity<TicketResponse> getTicketById(@PathVariable("ticketId") UUID ticketId) {
        log.debug("Get ticket request received. ticket_id: {}", ticketId);
        TicketResponse response = this.ticketService.getTicketById(ticketId);
        return ResponseEntity.ok(response);
    }
//    We are modifying only the assigned agent or ticket status, not replacing the entire ticket.
//
//    Therefore, PATCH is the appropriate HTTP method.
    @PatchMapping("/{ticketId}/assign")
    public ResponseEntity<TicketResponse> assignTicket(@PathVariable("ticketId") UUID ticketId, @Valid @RequestBody AssignTicketRequest request) {
        return ResponseEntity.ok(ticketService.assignTicket(ticketId, request));
    }

    /**
     * Changes the status of a ticket, for example OPEN to IN_PROGRESS.
     *
     * <p>The request must contain the new status and the ticket version the client last saw.
     *
     * @param ticketId id of the ticket to update
     * @param request  new status and expected version
     * @return 200 with the updated ticket
     */
    // PATCH is used because we change only one field, not the whole ticket.
    @PatchMapping("/{ticketId}/status")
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
    @GetMapping("/{ticketId}/history")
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
