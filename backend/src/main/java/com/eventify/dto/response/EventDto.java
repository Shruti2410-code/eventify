package com.eventify.dto.response;

import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.RegistrationStatus;

import java.time.Instant;

/**
 * Event representation returned by the API (PRD §8.4).
 */
public record EventDto(
        Long id,
        ClubSummary club,
        String title,
        String description,
        EventCategory category,
        VenueDto venue,
        Instant startTime,
        Instant endTime,
        Instant registrationDeadline,
        int capacity,
        long registeredCount,
        EventStatus status,
        Instant createdAt,
        Instant updatedAt,
        RegistrationStatus myRegistrationStatus,
        boolean registrationOpen
) {

    /**
     * Minimal club reference embedded in an event response (PRD §8.4: id, name).
     */
    public record ClubSummary(
            Long id,
            String name
    ) {
    }
}
