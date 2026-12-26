package com.helpdesk.ai.mapper;

import com.helpdesk.ai.dto.response.TicketResponse;
import com.helpdesk.ai.entity.Ticket;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Maps {@link Ticket} entities to {@link TicketResponse} DTOs. */
@Mapper(componentModel = "spring")
public interface TicketMapper {

    // MapStruct automatically maps fields that have the same name and compatible data types
    @Mapping(source = "customer.id", target = "customerId")
    @Mapping(source = "assignedAgent.id", target = "assignedAgentId")
    //source -> Ticket and target -> TicketResponse
    TicketResponse toResponse(Ticket ticket);
}
