package com.eventify.repository;

import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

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
     * Loads an event row with a pessimistic write lock. Used by registration to make
     * the capacity check race-safe (PRD §6.4).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Event e WHERE e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);

    /**
     * Public event search (PRD §8.3): PUBLISHED/COMPLETED only, with the listed filters.
     */
    @Query("""
            SELECT e FROM Event e
            WHERE e.status IN :statuses
              AND (:q IS NULL
                   OR LOWER(e.title) LIKE :q
                   OR LOWER(e.description) LIKE :q)
              AND (:clubId IS NULL OR e.club.id = :clubId)
              AND (:category IS NULL OR e.category = :category)
              AND (:venueId IS NULL OR e.venue.id = :venueId)
              AND (:fromTime IS NULL OR e.startTime >= :fromTime)
              AND (:toTime IS NULL OR e.startTime <= :toTime)
              AND (:upcomingOnly = false OR e.startTime > :now)
            """)
    Page<Event> searchPublic(@Param("statuses") List<EventStatus> statuses,
                             @Param("q") String q,
                             @Param("clubId") Long clubId,
                             @Param("category") EventCategory category,
                             @Param("venueId") Long venueId,
                             @Param("fromTime") Instant fromTime,
                             @Param("toTime") Instant toTime,
                             @Param("upcomingOnly") boolean upcomingOnly,
                             @Param("now") Instant now,
                             Pageable pageable);

    /**
     * Management event search (PRD §8.3): all statuses, optionally restricted to
     * the clubs managed by the current user. {@code allClubs} is used for SUPER_ADMIN.
     */
    @Query("""
            SELECT e FROM Event e
            WHERE (:allClubs = true OR e.club.id IN :clubIds)
              AND (:status IS NULL OR e.status = :status)
              AND (:clubId IS NULL OR e.club.id = :clubId)
            """)
    Page<Event> searchManage(@Param("allClubs") boolean allClubs,
                             @Param("clubIds") List<Long> clubIds,
                             @Param("status") EventStatus status,
                             @Param("clubId") Long clubId,
                             Pageable pageable);

    /**
     * Returns events for the given club/status whose half-open interval
     * {@code [startTime, endTime)} overlaps the requested {@code [start, end)}:
     * {@code startTime < end AND endTime > start}. {@code excludeEventId} may be
     * null; when present, the event currently being updated is ignored.
     *
     * <p>The pessimistic lock makes this a "current read" so that a publisher
     * waiting on the club row lock observes events committed while it waited,
     * even under MySQL's REPEATABLE READ isolation.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            SELECT e FROM Event e
            WHERE e.club.id = :clubId
              AND e.status = :status
              AND e.startTime < :end
              AND e.endTime > :start
              AND (:excludeEventId IS NULL OR e.id <> :excludeEventId)
            ORDER BY e.startTime ASC
            """)
    List<Event> findOverlappingEvents(@Param("clubId") Long clubId,
                                      @Param("status") EventStatus status,
                                      @Param("start") Instant start,
                                      @Param("end") Instant end,
                                      @Param("excludeEventId") Long excludeEventId);
}
