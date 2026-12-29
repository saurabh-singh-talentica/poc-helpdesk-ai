package com.helpdesk.ai.service;

import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.SupportAgentResponse;

/** Business operations for support agents. */
public interface SupportAgentService {
    /** Returns a page of active support agents. */
    PageResponse<SupportAgentResponse> getActiveAgents(int page, int size);
}
