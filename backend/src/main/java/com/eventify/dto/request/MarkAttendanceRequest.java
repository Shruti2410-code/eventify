package com.eventify.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body for {@code POST /api/attendance/mark} (PRD §8.3, §8.4).
 */
public record MarkAttendanceRequest(
        @NotBlank(message = "Token is required")
        String token
) {
}
