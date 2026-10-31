package com.eventify.service;

import java.time.Instant;

/**
 * Developer-owned conflict detection (PRD §7.1).
 *
 * <p>This interface must not be implemented by the coding agent. Only the
 * scaffolding is provided; {@link ConflictServiceImpl} contains no-op
 * placeholder bodies.
 */
public interface ConflictService {

    /** Throws VenueConflictException (code VENUE_CONFLICT) if the venue has an ACTIVE
     *  booking overlapping [start, end). Ignores bookings of excludeEventId (may be null). */
    void assertVenueAvailable(Long venueId, Instant start, Instant end, Long excludeEventId);

    /** Throws ClubConflictException (code CLUB_EVENT_CONFLICT) if the club has a PUBLISHED
     *  event overlapping [start, end). Ignores excludeEventId (may be null). */
    void assertClubFree(Long clubId, Instant start, Instant end, Long excludeEventId);
}
