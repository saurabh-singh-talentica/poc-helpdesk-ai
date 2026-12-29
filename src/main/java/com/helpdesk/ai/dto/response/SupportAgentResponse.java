package com.helpdesk.ai.dto.response;

import java.util.UUID;

/** Response payload representing a support agent. */
public record SupportAgentResponse(

        UUID id,
        String firstName,
        String lastName,
        String email,
        String location,
        boolean active

) {}
