package com.helpdesk.ai.controller;

import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.entity.Ticket;
import com.helpdesk.ai.service.TicketService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    @PostMapping
    public ResponseEntity<TicketResponse> createTicket(@Valid @RequestBody CreateTicketRequest request){
        TicketResponse ticketResponse = this.ticketService.createTicket(request);
        URI location = URI.create("/api/v1/tickets" + ticketResponse.id());
        return ResponseEntity.created(location).body(ticketResponse);
    }

    @GetMapping("/{ticketId}")
    public ResponseEntity<TicketResponse> getTicketById(@PathVariable("ticketId") UUID ticketId) {
        TicketResponse response = this.ticketService.getTicketById(ticketId);
        return ResponseEntity.ok(response);
    }
}
