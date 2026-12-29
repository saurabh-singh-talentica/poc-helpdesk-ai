package com.helpdesk.ai.mapper;

import com.helpdesk.ai.dto.response.CustomerResponse;
import com.helpdesk.ai.entity.Customer;
import org.mapstruct.Mapper;

/** Maps {@link Customer} entities to {@link CustomerResponse} DTOs. */
@Mapper(componentModel = "spring")
public interface CustomerMapper {
    CustomerResponse toResponse(Customer customer);
}
