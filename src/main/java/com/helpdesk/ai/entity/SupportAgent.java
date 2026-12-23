package com.helpdesk.ai.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "support_agents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupportAgent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(nullable = false)
    private boolean active;

    public SupportAgent(String fullName, String email) {
        this.fullName = fullName.strip();
        this.email = email.strip().toLowerCase(Locale.ROOT);
        this.active = true;
    }
}
