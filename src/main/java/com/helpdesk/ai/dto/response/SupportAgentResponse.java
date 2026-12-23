package com.helpdesk.ai.dto.response;

import java.util.UUID;

public record SupportAgentResponse(

        UUID id,
        String fullName,
        String email,
        boolean active

) {}
