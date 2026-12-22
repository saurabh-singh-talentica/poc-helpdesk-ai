package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.entity.Ticket;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.mapper.TicketMapper;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.TicketRepository;
import com.helpdesk.ai.service.TicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements TicketService {
    private final TicketRepository ticketRepository;
    private final CustomerRepository customerRepository;
    private final TicketMapper mapper;
    @Override
    public TicketResponse createTicket(CreateTicketRequest request) {
        final Customer customer = this.customerRepository.findById(request.customerId())
                .orElseThrow(()->new ResourceNotFoundException("Customer not exist with id " + request.customerId()));
        Ticket ticket = new Ticket(customer, request.subject(), request.description());
        final Ticket savedTicket = this.ticketRepository.save(ticket);
        return mapper.toResponse(savedTicket);
    }

    @Override
    @Transactional(readOnly = true)
    public TicketResponse getTicketById(UUID ticketId) {
        final Ticket ticket = this.ticketRepository.findById(ticketId)
                .orElseThrow(()->new ResourceNotFoundException("Ticket not present."));
        final TicketResponse response = this.mapper.toResponse(ticket);
        return response;
    }
}
