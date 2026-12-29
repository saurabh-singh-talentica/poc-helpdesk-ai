package com.helpdesk.ai.service;

import com.helpdesk.ai.dto.response.CustomerResponse;

import java.util.UUID;

/** Business operations for customers. */
public interface CustomerService {
    /** Returns a customer by id. */
    CustomerResponse getCustomerById(UUID customerId);
}
