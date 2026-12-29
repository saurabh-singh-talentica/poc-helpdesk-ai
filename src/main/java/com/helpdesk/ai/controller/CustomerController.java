package com.helpdesk.ai.controller;

import com.helpdesk.ai.dto.response.CustomerResponse;
import com.helpdesk.ai.security.TicketPermissions;
import com.helpdesk.ai.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** REST endpoints for viewing customers. */
@Tag(name = "Customers", description = "View customer profiles")
@Slf4j
@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    /** Returns a customer by id (customers may only view their own record). */
    @Operation(summary = "Get customer by ID", description = "Returns a customer profile by UUID. Customers can only access their own profile.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Customer found"),
            @ApiResponse(responseCode = "403", description = "Access denied"),
            @ApiResponse(responseCode = "404", description = "Customer not found")
    })
    @GetMapping("/{customerId}")
    @PreAuthorize(TicketPermissions.CUSTOMER_READ)
    public ResponseEntity<CustomerResponse> getCustomerById(@PathVariable("customerId") UUID customerId) {
        log.debug("Get customer request received. customer_id: {}", customerId);
        return ResponseEntity.ok(customerService.getCustomerById(customerId));
    }
}
