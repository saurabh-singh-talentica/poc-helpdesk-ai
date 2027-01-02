package com.helpdesk.ai.controller;

import com.helpdesk.ai.entity.SupportAgent;
import com.helpdesk.ai.entity.Ticket;
import com.helpdesk.ai.entity.TicketHistory;
import com.helpdesk.ai.enums.TicketStatus;
import com.helpdesk.ai.exception.GlobalExceptionHandler;
import com.helpdesk.ai.mapper.TicketHistoryMapper;
import com.helpdesk.ai.mapper.TicketMapper;
import com.helpdesk.ai.repository.TicketHistoryRepository;
import com.helpdesk.ai.repository.TicketRepository;
import com.helpdesk.ai.service.impl.TicketServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TicketRemarksTest {
    private final UUID id = UUID.randomUUID();
    private final TicketRepository tickets = mock();
    private final TicketHistoryRepository history = mock();
    private final TicketHistoryMapper historyMapper = Mappers.getMapper(TicketHistoryMapper.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var service = new TicketServiceImpl(tickets, mock(), mock(), history,
                Mappers.getMapper(TicketMapper.class), historyMapper, mock());
        mvc = MockMvcBuilders.standaloneSetup(new TicketController(service, mock()))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"remarks\":null", ",\"remarks\":\"\"", ",\"remarks\":\"   \""})
    void rejectsMissingOrBlankRemarksBeforeUpdatingTicket(String remarksField) throws Exception {
        String body = """
                {"status":"IN_PROGRESS","version":1%s}
                """.formatted(remarksField);
        mvc.perform(patch("/api/v1/tickets/{id}/status", id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.remarks").value("Remarks are required"));
        verifyNoInteractions(tickets, history);
    }

    @Test
    void recordsRemarksWithTheTransitionAndReturnsThemInHistory() throws Exception {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setVersion(1L);
        ticket.setStatus(TicketStatus.OPEN);
        ticket.assignTo(new SupportAgent("Ravi", "Dev", "ravi@example.com", null));
        when(tickets.findById(id)).thenReturn(Optional.of(ticket));
        doAnswer(call -> {
            ticket.setVersion(2L);
            return null;
        }).when(tickets).flush();

        mvc.perform(patch("/api/v1/tickets/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"IN_PROGRESS","version":1,"remarks":"  Checking login logs.  "}
                                """))
                .andExpect(status().isOk());

        var saved = ArgumentCaptor.forClass(TicketHistory.class);
        verify(history).save(saved.capture());
        var response = historyMapper.toResponse(saved.getValue());
        assertEquals("Checking login logs.", response.remarks());
        assertEquals(TicketStatus.OPEN, response.previousStatus());
        assertEquals(TicketStatus.IN_PROGRESS, response.newStatus());
        assertEquals(2L, response.ticketVersion());
    }
}
