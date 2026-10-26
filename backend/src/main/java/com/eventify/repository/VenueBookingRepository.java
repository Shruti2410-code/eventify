package com.eventify.repository;

import com.eventify.entity.BookingStatus;
import com.eventify.entity.VenueBooking;
import org.springframework.data.jpa.repository.JpaRepository;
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
     * Placeholder query method for venue overlap lookup — signature required by
     * {@link com.eventify.service.ConflictService} (PRD §7.1).
     * The developer must verify/extend the JPQL to meet the concurrency-safety
     * requirement (pessimistic write lock on venue row inside the transaction).
     * <p>
     * Returns all ACTIVE bookings for the given venue whose [start, end) range
     * overlaps [start, end), excluding the booking belonging to excludeEventId.
     * Half-open interval: A.start &lt; B.end AND A.end &gt; B.start.
     */
    @Query("SELECT vb FROM VenueBooking vb " +
           "WHERE vb.venue.id = :venueId " +
           "AND vb.status = :status " +
           "AND vb.event.id <> :excludeEventId " +
           "AND vb.startTime < :end AND vb.endTime > :start")
    List<VenueBooking> findOverlappingBookings(@Param("venueId") Long venueId,
                                               @Param("status") BookingStatus status,
                                               @Param("start") Instant start,
                                               @Param("end") Instant end,
                                               @Param("excludeEventId") Long excludeEventId);

    /**
     * Returns bookings for the given venue on a specific day.
     * Used by {@code /api/venues/{id}/availability} endpoint (PRD §8.3).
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
