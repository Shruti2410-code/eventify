package com.eventify.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Request body for {@code POST /api/events/{id}/attendance/manual} (PRD §8.3).
 */
public record ManualAttendanceRequest(
        @NotNull(message = "User id is required")
        Long userId
) {
}
