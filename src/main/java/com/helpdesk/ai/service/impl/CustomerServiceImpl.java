package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.response.CustomerResponse;
import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.mapper.CustomerMapper;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.security.CurrentUserService;
import com.helpdesk.ai.service.CustomerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Default {@link CustomerService} implementation. Manages customers. */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;
    private final CurrentUserService currentUserService;

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(UUID customerId) {
        log.debug("Fetching customer. customer_id: {}", customerId);
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> {
                    log.warn("Customer is not present. customer_id: {}", customerId);
                    return new ResourceNotFoundException("Customer not found with ID: " + customerId);
                });
        currentUserService.assertCanAccessCustomer(customer);
        return customerMapper.toResponse(customer);
    }
}
