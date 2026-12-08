package com.eventify.repository;

import com.eventify.entity.BookingStatus;
import com.eventify.entity.VenueBooking;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for {@link VenueBooking} (PRD §5.6).
 */
@Repository
public interface VenueBookingRepository extends JpaRepository<VenueBooking, Long> {

    Optional<VenueBooking> findByEventId(Long eventId);

    /**
     * Returns bookings for the given venue/status whose half-open interval
     * {@code [startTime, endTime)} overlaps the requested {@code [start, end)}:
     * {@code startTime < end AND endTime > start}. Back-to-back bookings are
     * therefore allowed.
     *
     * <p>{@code excludeEventId} may be null; when present, that event's booking
     * (for example the event currently being edited) is ignored.
     *
     * <p>The pessimistic lock is a "current read": inside a MySQL REPEATABLE READ
     * transaction it makes this lookup observe rows committed after the
     * transaction's snapshot was established. The venue row is separately locked
     * by {@link com.eventify.service.ConflictService} to serialise publishers.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            SELECT vb FROM VenueBooking vb
            WHERE vb.venue.id = :venueId
              AND vb.status = :status
              AND vb.startTime < :end
              AND vb.endTime > :start
              AND (:excludeEventId IS NULL OR vb.event.id <> :excludeEventId)
            ORDER BY vb.startTime ASC
            """)
    List<VenueBooking> findOverlappingBookings(@Param("venueId") Long venueId,
                                               @Param("status") BookingStatus status,
                                               @Param("start") Instant start,
                                               @Param("end") Instant end,
                                               @Param("excludeEventId") Long excludeEventId);

    /**
     * Returns active bookings for the given venue that intersect a day.
     * Used by {@code GET /api/venues/{id}/availability} (PRD §8.3).
     */
    @Query("SELECT vb FROM VenueBooking vb " +
           "WHERE vb.venue.id = :venueId " +
           "AND vb.status = :status " +
           "AND vb.startTime < :dayEnd AND vb.endTime > :dayStart")
    List<VenueBooking> findByVenueIdAndStatusAndDay(@Param("venueId") Long venueId,
                                                    @Param("status") BookingStatus status,
                                                    @Param("dayStart") Instant dayStart,
                                                    @Param("dayEnd") Instant dayEnd);
}
