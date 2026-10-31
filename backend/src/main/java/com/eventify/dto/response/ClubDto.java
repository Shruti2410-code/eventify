package com.eventify.dto.response;

/**
 * Club representation returned by the API (PRD §8.4).
 */
public record ClubDto(
        Long id,
        String name,
        String description,
        boolean active
) {
}
