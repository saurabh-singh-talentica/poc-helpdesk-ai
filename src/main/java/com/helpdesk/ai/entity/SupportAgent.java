package com.helpdesk.ai.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Locale;
import java.util.UUID;

/** Represents a support agent who handles assigned helpdesk tickets. */
@Entity
@Table(name = "support_agents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupportAgent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "first_name", nullable = false, length = 60)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 60)
    private String lastName;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "location", length = 150)
    private String location;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", unique = true)
    private AppUser user;

    @Column(nullable = false)
    private boolean active;

    public SupportAgent(String firstName, String lastName, String email, String location) {
        this.firstName = firstName.strip();
        this.lastName = lastName.strip();
        this.email = email.strip().toLowerCase(Locale.ROOT);
        this.location = location == null || location.isBlank() ? null : location.strip();
        this.active = true;
    }

    /** Links this support agent profile to its authentication {@link AppUser} account. */
    public void linkUser(AppUser user) {
        this.user = user;
    }
}
