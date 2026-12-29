package com.helpdesk.ai.service;

import com.helpdesk.ai.dto.request.CreateCustomerRequest;
import com.helpdesk.ai.dto.response.CustomerResponse;

import java.util.UUID;

/** Business operations for customers. */
public interface CustomerService {
    /** Creates a new customer with a unique email. */
    CustomerResponse createCustomer(CreateCustomerRequest request);

    /** Returns a customer by id. */
    CustomerResponse getCustomerById(UUID customerId);
}
