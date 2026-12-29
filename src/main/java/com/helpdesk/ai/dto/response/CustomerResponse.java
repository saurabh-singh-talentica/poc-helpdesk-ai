package com.helpdesk.ai.dto.response;

import java.util.UUID;

/** Response payload representing a customer profile. */
public record CustomerResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String location
) {}
