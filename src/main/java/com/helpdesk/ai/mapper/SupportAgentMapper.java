package com.helpdesk.ai.mapper;

import com.helpdesk.ai.dto.response.SupportAgentResponse;
import com.helpdesk.ai.entity.SupportAgent;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SupportAgentMapper {
    SupportAgentResponse toResponse(SupportAgent agent);
    //SupportAgent toEntity()
}
