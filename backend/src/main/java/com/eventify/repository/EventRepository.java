package com.eventify.repository;

import com.eventify.entity.Event;
import com.eventify.entity.EventStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Spring Data repository for {@link Event} (PRD §5.5).
 */
@Repository
public interface EventRepository extends JpaRepository<Event, Long> {

    Page<Event> findAllByStatusIn(List<EventStatus> statuses, Pageable pageable);

    Page<Event> findAllByClubIdInAndStatusIn(List<Long> clubIds, List<EventStatus> statuses, Pageable pageable);

    Page<Event> findAllByClubIdIn(List<Long> clubIds, Pageable pageable);

    /**
     * Find events whose status is PUBLISHED and end_time has passed (for auto-complete job).
     */
    List<Event> findAllByStatusAndEndTimeBefore(EventStatus status, Instant now);

    /**
     * Placeholder query method for club clash detection — signature provided
     * for use by {@link com.eventify.service.ConflictService} (PRD §7.1).
     * The developer must provide the full JPQL/native query implementation.
     * <p>
     * Checks whether the club has a PUBLISHED event whose [start, end) range
     * overlaps [start, end), excluding the given event id.
     * Using half-open interval: A.start &lt; B.end AND A.end &gt; B.start.
     */
    @Query("SELECT COUNT(e) > 0 FROM Event e " +
           "WHERE e.club.id = :clubId " +
           "AND e.status = 'PUBLISHED' " +
           "AND e.id <> :excludeEventId " +
           "AND e.startTime < :end AND e.endTime > :start")
    boolean existsClubConflict(@Param("clubId") Long clubId,
                               @Param("start") Instant start,
                               @Param("end") Instant end,
                               @Param("excludeEventId") Long excludeEventId);
}
