package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.config.UserAuthBootstrapRunner;
import com.helpdesk.ai.dto.request.CreateAgentRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.SupportAgentResponse;
import com.helpdesk.ai.entity.AppUser;
import com.helpdesk.ai.entity.SupportAgent;
import com.helpdesk.ai.enums.UserRole;
import com.helpdesk.ai.exception.ConflictException;
import com.helpdesk.ai.mapper.SupportAgentMapper;
import com.helpdesk.ai.repository.AppUserRepository;
import com.helpdesk.ai.repository.SupportAgentRepository;
import com.helpdesk.ai.service.SupportAgentService;
import com.helpdesk.ai.utils.PaginationUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** Default {@link SupportAgentService} implementation. Manages support agents and their DB login accounts. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportAgentServiceImpl implements SupportAgentService {

    private final SupportAgentRepository supportAgentRepository;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final SupportAgentMapper mapper;

    /**
     * Creates a support agent and its linked {@link AppUser} login account with role {@code AGENT}.
     *
     * @throws ConflictException if an agent or user with the same email already exists
     */
    @Override
    @Transactional
    public SupportAgentResponse createAgent(CreateAgentRequest createAgentRequest) {
        String normalizedEmail = createAgentRequest.email().strip().toLowerCase(Locale.ROOT);
        if (this.supportAgentRepository.findByEmailIgnoreCase(normalizedEmail).isPresent()
                || this.appUserRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            log.warn("Support agent creation rejected, duplicate found. conflict_field: email");
            throw new ConflictException("Support agent already exist with this email " + normalizedEmail);
        }

        boolean usingTempPassword = createAgentRequest.password() == null || createAgentRequest.password().isBlank();
        String rawPassword = usingTempPassword
                ? UserAuthBootstrapRunner.DEFAULT_TEMP_PASSWORD
                : createAgentRequest.password();

        AppUser user = appUserRepository.save(new AppUser(
                normalizedEmail,
                passwordEncoder.encode(rawPassword),
                UserRole.AGENT,
                true,
                usingTempPassword
        ));

        SupportAgent agent = new SupportAgent(
                createAgentRequest.firstName(),
                createAgentRequest.lastName(),
                normalizedEmail,
                createAgentRequest.location()
        );
        agent.linkUser(user);
        SupportAgent savedAgent = this.supportAgentRepository.save(agent);
        log.info("Support agent created. agent_id: {}, user_id: {}", savedAgent.getId(), user.getId());
        return mapper.toResponse(savedAgent);
    }

    /** Returns active agents, sorted by first name, last name, and id, one page at a time. */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<SupportAgentResponse> getActiveAgents(int page, int size) {
        log.debug("Fetching active agents. page: {}, size: {}", page, size);
        Pageable pageable = PaginationUtils.create(page, size,
                Sort.by("firstName").ascending().and(Sort.by("lastName").ascending()).and(Sort.by("id")));

        return PageResponse.from(supportAgentRepository.findAllByActiveTrue(pageable)
                .map(mapper::toResponse));
    }
}
