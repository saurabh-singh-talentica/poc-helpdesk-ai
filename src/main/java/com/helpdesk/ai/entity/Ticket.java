package com.helpdesk.ai.entity;

import com.helpdesk.ai.enums.TicketStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tickets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    //Multiple ticket belong one customer
    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumn(name = "customer_id",nullable = false)
    private Customer customer;

    @Column(name = "subject", nullable = false,length = 200)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)  //Store the enum name instead of its numeric position
    @Column(name = "status",nullable = false,length = 30)
    private TicketStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Ticket(Customer customer, String subject, String description) {
        this.customer = customer;
        this.subject = subject.strip();
        this.description = description.strip();
        this.status = TicketStatus.OPEN;
        this.createdAt = Instant.now();
    }
}
