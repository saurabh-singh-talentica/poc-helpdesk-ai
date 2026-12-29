package com.helpdesk.ai.security;

import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.entity.Ticket;
import com.helpdesk.ai.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Helper for inspecting the authenticated user's roles and enforcing resource
 * ownership rules (customers can only access their own profile and tickets).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CurrentUserService {

    private final CustomerRepository customerRepository;

    public boolean isStaff() {
        return hasAnyRole("ROLE_ADMIN", "ROLE_AGENT", "ROLE_READER");
    }

    public boolean isCustomerOnly() {
        return hasAnyRole("ROLE_CUSTOMER") && !isStaff();
    }

    /**
     * Resolves the owning {@link Customer} when a customer creates a ticket.
     * Uses the authenticated principal's email ({@code Authentication#getName()}).
     */
    public Optional<Customer> resolveCustomerForTicketCreation(UUID requestedCustomerId) {
        if (!isCustomerOnly()) {
            return Optional.empty();
        }
        Customer ownCustomer = loadAuthenticatedCustomer();
        if (requestedCustomerId != null && !Objects.equals(requestedCustomerId, ownCustomer.getId())) {
            log.warn("Ticket creation denied: customer_id mismatch. own_customer_id: {}, requested_customer_id: {}",
                    ownCustomer.getId(), requestedCustomerId);
            throw new AccessDeniedException("Customers can only create tickets for themselves.");
        }
        return Optional.of(ownCustomer);
    }

    /** Ensures a {@code CUSTOMER} can only read their own tickets (works even on cache hits). */
    public void assertCanAccessTicket(UUID ticketId, UUID ticketCustomerId) {
        if (!isCustomerOnly()) {
            return;
        }
        Customer ownCustomer = loadAuthenticatedCustomer();
        if (!Objects.equals(ticketCustomerId, ownCustomer.getId())) {
            log.warn("Ticket access denied: ownership mismatch. ticket_id: {}, customer_id: {}",
                    ticketId, ownCustomer.getId());
            throw new AccessDeniedException("You do not have permission to access this ticket.");
        }
    }

    /** Ensures a {@code CUSTOMER} can only read their own tickets. Staff can read any ticket. */
    public void assertCanAccessTicket(Ticket ticket) {
        assertCanAccessTicket(ticket.getId(), ticket.getCustomer().getId());
    }

    /** Ensures a {@code CUSTOMER} can only read their own customer profile. Staff can read any customer. */
    public void assertCanAccessCustomer(Customer targetCustomer) {
        if (!isCustomerOnly()) {
            return;
        }
        Customer ownCustomer = loadAuthenticatedCustomer();
        if (!Objects.equals(targetCustomer.getId(), ownCustomer.getId())) {
            log.warn("Customer access denied: ownership mismatch. target_customer_id: {}, own_customer_id: {}",
                    targetCustomer.getId(), ownCustomer.getId());
            throw new AccessDeniedException("You do not have permission to access this customer profile.");
        }
    }

    private Customer loadAuthenticatedCustomer() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new AccessDeniedException("Authentication is required.");
        }
        return customerRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("Customer profile not found for authenticated user."));
    }

    private boolean hasAnyRole(String... roles) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        for (GrantedAuthority authority : auth.getAuthorities()) {
            for (String role : roles) {
                if (role.equals(authority.getAuthority())) {
                    return true;
                }
            }
        }
        return false;
    }
}
