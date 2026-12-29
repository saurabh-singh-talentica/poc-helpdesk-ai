package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.request.CreateCustomerRequest;
import com.helpdesk.ai.dto.response.CustomerResponse;
import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.exception.ConflictException;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.mapper.CustomerMapper;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.security.CurrentUserService;
import com.helpdesk.ai.service.CustomerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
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
    @Transactional
    public CustomerResponse createCustomer(CreateCustomerRequest request) {
        String normalizedEmail = request.email().strip().toLowerCase(Locale.ROOT);
        if (customerRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            log.warn("Customer creation rejected, duplicate found. conflict_field: email");
            throw new ConflictException("Customer already exists with this email.");
        }
        Customer customer = new Customer(
                request.firstName(),
                request.lastName(),
                normalizedEmail,
                request.location()
        );
        Customer saved = customerRepository.save(customer);
        log.info("Customer created. customer_id: {}", saved.getId());
        return customerMapper.toResponse(saved);
    }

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
