package com.helpdesk.ai.service.impl;


import com.helpdesk.ai.dto.request.CreateAgentRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.SupportAgentResponse;
import com.helpdesk.ai.entity.SupportAgent;
import com.helpdesk.ai.exception.ConflictException;
import com.helpdesk.ai.mapper.SupportAgentMapper;
import com.helpdesk.ai.repository.SupportAgentRepository;
import com.helpdesk.ai.service.SupportAgentService;
import com.helpdesk.ai.utils.PaginationUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Default {@link SupportAgentService} implementation. Manages support agents.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportAgentServiceImpl implements SupportAgentService {
    private final SupportAgentRepository supportAgentRepository;
    private final SupportAgentMapper mapper;

    /**
     * Creates a support agent with a unique email.
     *
     * @throws ConflictException if an agent with the same email already exists
     */
    @Override
    public SupportAgentResponse createAgent(CreateAgentRequest createAgentRequest) {
        Optional<SupportAgent> supportAgent = this.supportAgentRepository.findByEmail(createAgentRequest.email());
        if(supportAgent.isPresent()){
            log.warn("Support agent creation rejected, duplicate found. conflict_field: email");
            throw new ConflictException("Support agent already exist with this email " + createAgentRequest.email());
        }else {
            SupportAgent agent = new SupportAgent(createAgentRequest.fullName(),createAgentRequest.email());
            SupportAgent savedAgent = this.supportAgentRepository.save(agent);
            log.info("Support agent created. agent_id: {}", savedAgent.getId());
            return mapper.toResponse(savedAgent);
        }
    }

    /** Returns active agents, sorted by name, one page at a time. */
    @Override
    public PageResponse<SupportAgentResponse> getActiveAgents(int page, int size) {
        log.debug("Fetching active agents. page: {}, size: {}", page, size);
        Pageable pageable = PaginationUtils.create(page,size,
                Sort.by("fullName").ascending().and(Sort.by("id")));

        return PageResponse.from(supportAgentRepository.findAllByActiveTrue(pageable)
                .map(mapper::toResponse));
    }
}
