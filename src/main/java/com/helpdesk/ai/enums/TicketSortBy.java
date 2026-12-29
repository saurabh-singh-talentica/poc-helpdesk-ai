package com.helpdesk.ai.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// == Need to check
@Getter
@RequiredArgsConstructor
public enum TicketSortBy {

    CREATED_AT("createdAt"),
    SUBJECT("subject"),
    STATUS("status");

    private final String field;
}
