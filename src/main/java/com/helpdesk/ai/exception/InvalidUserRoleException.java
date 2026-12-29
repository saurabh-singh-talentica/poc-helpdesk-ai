package com.helpdesk.ai.exception;

public class InvalidUserRoleException extends RuntimeException {
    public InvalidUserRoleException(Throwable cause) {
        super("Invalid user role. Use CUSTOMER or AGENT.", cause);
    }
}
