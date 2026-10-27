package com.eventify.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Request body for {@code PATCH /api/users/{id}/active} (PRD §8.3).
 */
public record ActiveUpdateRequest(

        @NotNull(message = "Active is required")
        Boolean active
) {
}
