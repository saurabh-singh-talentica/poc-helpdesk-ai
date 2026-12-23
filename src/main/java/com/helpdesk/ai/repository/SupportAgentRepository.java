package com.helpdesk.ai.repository;

import com.helpdesk.ai.entity.SupportAgent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/** Data access for {@link SupportAgent}. */
@Repository
public interface SupportAgentRepository extends JpaRepository<SupportAgent, UUID> {
    Optional<SupportAgent> findByEmail(String email);
    Page<SupportAgent> findAllByActiveTrue(Pageable pageable);
    boolean existsByEmail(String email);
}
