package com.helpdesk.ai.entity;

import com.helpdesk.ai.enums.TicketStatus;
import com.helpdesk.ai.exception.ConflictException;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tickets")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    //Multiple ticket belong one customer
    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumn(name = "customer_id",nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_agent_id")
    private SupportAgent assignedAgent;

    @Column(name = "subject", nullable = false,length = 200)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)  //Store the enum name instead of its numeric position
    @Column(name = "status",nullable = false,length = 30)
    private TicketStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    public Ticket(Customer customer, String subject, String description) {
        this.customer = customer;
        this.subject = subject.strip();
        this.description = description.strip();
        this.status = TicketStatus.OPEN;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void assignTo(SupportAgent agent) {
        if (status != TicketStatus.OPEN && status != TicketStatus.IN_PROGRESS) {
            throw new ConflictException(
                    "Cannot assign ticket in status: " + status
            );
        }

        if (!agent.isActive()) {
            throw new ConflictException(
                    "Cannot assign ticket to an inactive agent"
            );
        }

        this.assignedAgent = agent;
        this.updatedAt = Instant.now();
    }

    public void changeStatus(TicketStatus newStatus) {
        if (this.status == newStatus) {
            return;
        }

        if (!this.status.canTicketTransitionTo(newStatus)) {
            throw new ConflictException(
                    "Invalid status transition from "
                            + this.status + " to " + newStatus
            );
        }

        if (newStatus == TicketStatus.IN_PROGRESS && assignedAgent == null) {
            throw new ConflictException(
                    "Ticket must have an assigned agent"
            );
        }

        this.status = newStatus;
        this.updatedAt = Instant.now();
    }
}
