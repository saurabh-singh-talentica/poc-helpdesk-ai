package com.helpdesk.ai.config;

import com.helpdesk.ai.entity.AppUser;
import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.entity.SupportAgent;
import com.helpdesk.ai.enums.UserRole;
import com.helpdesk.ai.repository.AppUserRepository;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.SupportAgentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Ensures a default local ADMIN account exists and backfills {@code users} login records
 * for any pre-existing {@link Customer} and {@link SupportAgent} rows that do not yet have a linked user.
 *
 * <p>Backfilled existing users receive a temporary password ({@code ChangeMe@123}) with
 * {@code mustChangePassword = true}. Inactive support agents are created with {@code enabled = false}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserAuthBootstrapRunner implements ApplicationRunner {

    public static final String DEFAULT_ADMIN_EMAIL = "admin@helpdesk.local";
    public static final String DEFAULT_ADMIN_PASSWORD = "Admin@123";
    public static final String DEFAULT_TEMP_PASSWORD = "ChangeMe@123";

    private final AppUserRepository appUserRepository;
    private final CustomerRepository customerRepository;
    private final SupportAgentRepository supportAgentRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!appUserRepository.existsByEmailIgnoreCase(DEFAULT_ADMIN_EMAIL)) {
            AppUser admin = new AppUser(
                    DEFAULT_ADMIN_EMAIL,
                    passwordEncoder.encode(DEFAULT_ADMIN_PASSWORD),
                    UserRole.ADMIN,
                    true,
                    false
            );
            appUserRepository.save(admin);
            log.info("Default ADMIN user created. user_id: {}", admin.getId());
        }

        List<Customer> unlinkedCustomers = customerRepository.findAllByUserIsNull();
        for (Customer customer : unlinkedCustomers) {
            AppUser user = appUserRepository.findByEmailIgnoreCase(customer.getEmail())
                    .orElseGet(() -> appUserRepository.save(new AppUser(
                            customer.getEmail(),
                            passwordEncoder.encode(DEFAULT_TEMP_PASSWORD),
                            UserRole.CUSTOMER,
                            true,
                            true
                    )));
            customer.linkUser(user);
            customerRepository.save(customer);
            log.info("Linked existing customer to DB auth user. customer_id: {}, user_id: {}",
                    customer.getId(), user.getId());
        }

        List<SupportAgent> unlinkedAgents = supportAgentRepository.findAllByUserIsNull();
        for (SupportAgent agent : unlinkedAgents) {
            AppUser user = appUserRepository.findByEmailIgnoreCase(agent.getEmail())
                    .orElseGet(() -> appUserRepository.save(new AppUser(
                            agent.getEmail(),
                            passwordEncoder.encode(DEFAULT_TEMP_PASSWORD),
                            UserRole.AGENT,
                            agent.isActive(),
                            true
                    )));
            agent.linkUser(user);
            supportAgentRepository.save(agent);
            log.info("Linked existing support agent to DB auth user. agent_id: {}, user_id: {}",
                    agent.getId(), user.getId());
        }
    }
}
