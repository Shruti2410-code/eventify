package com.eventify.service;

import java.time.Instant;

/**
 * Venue and club conflict detection (PRD §6.3, §7.1).
 *
 * <p>Implementations are called from {@code EventService.publish()} and
 * {@code EventService.update()} inside the transaction that writes the venue
 * booking. They must be implemented in a concurrency-safe way.
 */
public interface ConflictService {

    /** Throws VenueConflictException (code VENUE_CONFLICT) if the venue has an ACTIVE
     *  booking overlapping [start, end). Ignores bookings of excludeEventId (may be null). */
    void assertVenueAvailable(Long venueId, Instant start, Instant end, Long excludeEventId);

    /** Throws ClubConflictException (code CLUB_EVENT_CONFLICT) if the club has a PUBLISHED
     *  event overlapping [start, end). Ignores excludeEventId (may be null). */
    void assertClubFree(Long clubId, Instant start, Instant end, Long excludeEventId);
}
