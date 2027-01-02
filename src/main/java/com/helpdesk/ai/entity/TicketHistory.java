package com.helpdesk.ai.entity;

import com.helpdesk.ai.enums.TicketEventType;
import com.helpdesk.ai.enums.TicketStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Principles applied:
 * SRP : This entity represent audit events.
 * Encapsulation: Wrapping data varables and method into a sing unit - a class while restricting direct access to the data.
 */
@Entity
@Table(name = "ticket_history")
@Getter
@NoArgsConstructor
public class TicketHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "ticket_id",nullable = false,updatable = false)
    private UUID ticketId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type",nullable = false,length = 25,updatable = false)
    private TicketEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 30, updatable = false)
    private TicketStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", length = 30, updatable = false)
    private TicketStatus newStatus;

    /** Explanation supplied with a status change. Older events may have no remarks. */
    @Column(name = "remarks", columnDefinition = "TEXT", updatable = false)
    private String remarks;

    @Column(name = "previous_agent_id", updatable = false)
    private UUID previousAgentId;

    @Column(name = "new_agent_id", updatable = false)
    private UUID newAgentId;

    @Column(name = "ticket_version", nullable = false, updatable = false)
    private Long ticketVersion;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    private TicketHistory(Ticket ticket,TicketEventType eventType, TicketStatus previousStatus,TicketStatus newStatus, UUID previousAgentId, UUID newAgentId){
        this.ticketId = ticket.getId();
        this.eventType = eventType;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.previousAgentId = previousAgentId;
        this.newAgentId = newAgentId;
        this.ticketVersion = ticket.getVersion();
        this.occurredAt = Instant.now();
    }

    /**
     * Creates a history record when a new ticket is created.
     *
     * @param ticket the newly created ticket
     * @return ticket creation history
     */
    public static TicketHistory created(Ticket ticket){
        return new TicketHistory(ticket,TicketEventType.CREATED,null,ticket.getStatus(),null,null);
    }

    /**
     * Records the initial assignment or reassignment of a ticket.
     *
     * @param ticket the affected ticket
     * @param previousAgentId the previous agent ID, null for initial assignment
     * @param newAgentId the newly assigned agent ID
     * @return ticket assignment history
     */
    public static TicketHistory assignmentChanged(Ticket ticket,UUID previousAgentId,UUID newAgentId){
        TicketEventType eventType = previousAgentId == null? TicketEventType.ASSIGNED:TicketEventType.REASSIGNED;
        return new TicketHistory(ticket,eventType,null,null,previousAgentId,newAgentId);
    }

    /**
     * Records a ticket status transition for audit purposes.
     *
     * @param ticket the affected ticket
     * @param previousStatus the status before the change
     * @param remarks the reason for the change, visible in ticket history
     * @return ticket status change history
     */
    public static TicketHistory statusChanged(Ticket ticket, TicketStatus previousStatus, String remarks) {
        if (remarks == null || remarks.isBlank()) {
            throw new IllegalArgumentException("Remarks are required");
        }
        TicketHistory event = new TicketHistory(ticket, TicketEventType.STATUS_CHANGED,
                previousStatus, ticket.getStatus(), null, null);
        event.remarks = remarks.strip();
        return event;
    }
}
