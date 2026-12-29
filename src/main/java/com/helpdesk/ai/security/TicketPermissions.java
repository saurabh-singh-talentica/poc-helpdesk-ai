package com.helpdesk.ai.security;

/**
 * Spring Security SpEL permission expressions for role-based API authorization.
 */
public final class TicketPermissions {

    private TicketPermissions() {
    }

    /** Customers (own tickets), readers, agents, and admins can read tickets and ticket history. */
    public static final String READ = "hasAnyRole('CUSTOMER', 'READER', 'AGENT', 'ADMIN')";

    /** Customers (for themselves), agents, and admins can create tickets. */
    public static final String CREATE = "hasAnyRole('CUSTOMER', 'AGENT', 'ADMIN')";

    /** Agents and admins can update ticket status. */
    public static final String WRITE = "hasAnyRole('AGENT', 'ADMIN')";

    /** Only admins can assign or reassign tickets to support agents. */
    public static final String ASSIGN = "hasRole('ADMIN')";

    /** Agents and admins can create customer records. */
    public static final String CUSTOMER_CREATE = "hasAnyRole('AGENT', 'ADMIN')";

    /** Customers (own profile), readers, agents, and admins can view customer profiles. */
    public static final String CUSTOMER_READ = "hasAnyRole('CUSTOMER', 'READER', 'AGENT', 'ADMIN')";

    /** Only admins can create support agents. */
    public static final String AGENT_CREATE = "hasRole('ADMIN')";

    /** Agents and admins can list active support agents. */
    public static final String AGENT_READ = "hasAnyRole('AGENT', 'ADMIN')";
}
