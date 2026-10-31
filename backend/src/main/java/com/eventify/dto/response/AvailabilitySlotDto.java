package com.eventify.dto.response;

import java.time.Instant;

/**
 * One active booking shown by {@code GET /api/venues/{id}/availability}
 * (PRD §8.3: eventId, title, startTime, endTime).
 */
public record AvailabilitySlotDto(
        Long eventId,
        String title,
        Instant startTime,
        Instant endTime
) {
}
