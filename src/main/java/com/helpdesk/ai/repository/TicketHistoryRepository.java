package com.helpdesk.ai.repository;

import com.helpdesk.ai.entity.TicketHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/** Database access for {@link TicketHistory} (the ticket audit trail). */
@Repository
public interface TicketHistoryRepository extends JpaRepository<TicketHistory, UUID> {
    /**
     * Finds the history rows of one ticket, one page at a time.
     *
     * <p>Spring Data builds the query from the method name:
     * {@code WHERE ticket_id = ?}. Sorting comes from the {@code Pageable}.
     *
     * @param ticketId id of the ticket
     * @param pageable page number, page size and sort order
     * @return a page of history rows (empty if the ticket has none)
     */
    Page<TicketHistory> findAllByTicketId(UUID ticketId, Pageable pageable);
}
