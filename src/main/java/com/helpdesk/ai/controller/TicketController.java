package com.helpdesk.ai.controller;

import com.helpdesk.ai.dto.request.AssignTicketRequest;
import com.helpdesk.ai.dto.request.CreateTicketRequest;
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

//    @PatchMapping("/{ticketId}/status")
//    public ResponseEntity<TicketResponse> updateTicketStatus(
//
//            @PathVariable("ticketId") UUID ticketId,
//
//            @Valid @RequestBody
//            UpdateTicketStatusRequest request) {
//
//        return ResponseEntity.ok(
//                ticketService.updateTicketStatus(ticketId, request)
//        );
//    }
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
