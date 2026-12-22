package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.request.CreateTicketRequest;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.TicketRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private CustomerRepository customerRepository;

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
        when(ticketRepository.findById(customerId)).thenReturn(Optional.empty());
        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,()->ticketService.createTicket(request));
        assertEquals("Customer not exist with id " +customerId,exception.getStackTrace());
    }

    @Test
    void createTicket_createdTicketSuccessfully() {

    }

    @Test
    void getTicketById() {
    }
}