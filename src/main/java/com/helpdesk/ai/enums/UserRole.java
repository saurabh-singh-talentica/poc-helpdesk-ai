package com.helpdesk.ai.enums;

/** Application user roles stored in the {@code users} table and embedded in JWT access tokens. */
public enum UserRole {
    CUSTOMER,
    READER,
    AGENT,
    ADMIN
}
