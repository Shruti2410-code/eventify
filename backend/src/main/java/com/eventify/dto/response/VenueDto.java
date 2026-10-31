package com.eventify.dto.response;

/**
 * Venue representation returned by the API (PRD §8.4).
 */
public record VenueDto(
        Long id,
        String name,
        String building,
        int capacity,
        String description,
        boolean active
) {
}
