package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.entity.Ticket;
import com.helpdesk.ai.enums.TicketStatus;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.mapper.TicketMapper;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.TicketRepository;
import com.helpdesk.ai.security.CurrentUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private TicketMapper mapper;

    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private TicketServiceImpl ticketService;

    @Test
    void createTicket_customerDoesNotExist(){
        UUID customerId = UUID.randomUUID();
        CreateTicketRequest request = new CreateTicketRequest(
                customerId,
                "Login failed",
                "Unable to access my account"
        );
        when(currentUserService.resolveCustomerForTicketCreation(customerId)).thenReturn(Optional.empty());
        when(customerRepository.findById(customerId)).thenReturn(Optional.empty());
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,()->ticketService.createTicket(request));
        assertEquals("Customer not exist with id " +customerId,exception.getMessage());
        verify(ticketRepository, never()).save(any());
    }

//    @Test
//    void createTicket_createdTicketSuccessfully() {
//
//        UUID customerId = UUID.randomUUID();
//        UUID ticketId = UUID.randomUUID();
//
//        CreateTicketRequest request = new CreateTicketRequest(
//                customerId,
//                "Login failed",
//                "Unable to access my account"
//        );
//
//        Customer customer = new Customer();
//        customer.setId(customerId);
//        customer.setEmail("test@gmail.com");
//        customer.setFullName("test");
//
//        Ticket ticket = new Ticket();
//        ticket.setId(ticketId);
//        ticket.setCustomer(customer);
//        ticket.setSubject(request.subject());
//        ticket.setDescription(request.description());
//        ticket.setStatus(TicketStatus.OPEN);
//        ticket.setCreatedAt(Instant.now());
//
//        TicketResponse expectedResponse = new TicketResponse(
//                ticketId,
//                customerId,
//                ticket.getSubject(),
//                ticket.getDescription(),
//                ticket.getStatus(),
//                ticket.getCreatedAt(),
//                "",""
//        );
//
//        // Mock dependencies
//        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
//        when(ticketRepository.save(any(Ticket.class))).thenReturn(ticket);
//        when(mapper.toResponse(ticket)).thenReturn(expectedResponse);
//
//        // Execute service method
//        TicketResponse response = ticketService.createTicket(request);
//
//        // Validate response
//        assertEquals(expectedResponse, response);
//
//        verify(customerRepository).findById(customerId);
//        verify(ticketRepository).save(any(Ticket.class));
//        verify(mapper).toResponse(ticket);
//    }

//    @Test
//    void getTicketById_positiveScenario_ticketExist() {
//        final UUID ticketId = UUID.randomUUID();
//        UUID customerId = UUID.randomUUID();
//        Customer customer = new Customer();
//        customer.setId(customerId);
//        customer.setEmail("test@gmail.com");
//        customer.setFullName("test");
//        Ticket ticket = new Ticket();
//        ticket.setId(ticketId);
//        ticket.setCustomer(customer);
//        ticket.setSubject("Unable to login.");
//        ticket.setDescription("Unable to login. Please check.");
//        ticket.setStatus(TicketStatus.OPEN);
//        ticket.setCreatedAt(Instant.now());
//        TicketResponse expectedResponse = new TicketResponse(
//                ticketId,
//                customerId,
//                ticket.getSubject(),
//                ticket.getDescription(),
//                ticket.getStatus(),
//                ticket.getCreatedAt()
//        );
//        when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(ticket));
//        when(mapper.toResponse(ticket)).thenReturn(expectedResponse);
//
//        TicketResponse response = this.ticketService.getTicketById(ticketId);
//        assertEquals(ticketId,response.id());
//        assertEquals(customerId,response.customerId());
//    }
}