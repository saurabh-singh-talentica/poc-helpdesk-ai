package com.helpdesk.ai.mapper;

import com.helpdesk.ai.dto.response.TicketHistoryResponse;
import com.helpdesk.ai.entity.TicketHistory;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface TicketHistoryMapper {

    TicketHistoryResponse toResponse(TicketHistory history);
}
