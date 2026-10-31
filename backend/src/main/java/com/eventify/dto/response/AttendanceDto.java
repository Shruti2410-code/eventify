package com.eventify.dto.response;

import com.eventify.entity.AttendanceMethod;

import java.time.Instant;

/**
 * Attendance representation returned by the API (PRD §8.4).
 */
public record AttendanceDto(
        Long id,
        Long eventId,
        UserSummary user,
        Instant markedAt,
        AttendanceMethod method
) {

    /**
     * Minimal user reference embedded in an attendance response (PRD §8.4).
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
