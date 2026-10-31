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
     *
     * <p>The developer must implement the real lookup with half-open overlap
     * ({@code A.start < B.end AND A.end > B.start}), ACTIVE bookings only,
     * ignoring {@code excludeEventId} when it is null, and must take a
     * pessimistic write lock on the venue row for concurrency safety.
     */
    // TODO(DEV): implement per PRD §7.1
    default List<VenueBooking> findOverlappingBookings(Long venueId,
                                                       BookingStatus status,
                                                       Instant start,
                                                       Instant end,
                                                       Long excludeEventId) {
        throw new UnsupportedOperationException("TODO(DEV): implement per PRD §7.1");
    }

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
