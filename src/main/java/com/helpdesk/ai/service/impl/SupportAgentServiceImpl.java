package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.SupportAgentResponse;
import com.helpdesk.ai.entity.SupportAgent;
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

/** Default {@link SupportAgentService} implementation. Manages support agents. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportAgentServiceImpl implements SupportAgentService {

    private final SupportAgentRepository supportAgentRepository;
    private final SupportAgentMapper mapper;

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
