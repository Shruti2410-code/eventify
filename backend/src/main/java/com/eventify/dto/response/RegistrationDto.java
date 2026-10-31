package com.eventify.dto.response;

import com.eventify.entity.EventStatus;
import com.eventify.entity.RegistrationStatus;

import java.time.Instant;

/**
 * Registration representation returned by the API (PRD §8.4).
 */
public record RegistrationDto(
        Long id,
        EventSummary event,
        UserSummary user,
        RegistrationStatus status,
        Instant registeredAt
) {

    /**
     * Event summary embedded in a registration response (PRD §8.4).
     */
    public record EventSummary(
            Long id,
            String title,
            Instant startTime,
            Instant endTime,
            EventStatus status
    ) {
    }

    /**
     * User summary embedded in a registration response (PRD §8.4).
     */
    public record UserSummary(
            Long id,
            String name,
            String rollNumber,
            String department,
            Integer yearOfStudy
    ) {
    }
}
