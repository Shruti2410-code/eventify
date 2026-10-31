package com.eventify.dto.request;

import jakarta.validation.constraints.Size;

/**
 * Optional body for {@code POST /api/events/{id}/cancel} (PRD §8.3).
 * The reason is accepted for API compatibility but is not persisted because
 * the PRD data model has no cancellation-reason column.
 */
public record CancelEventRequest(

        @Size(max = 255, message = "Reason must be at most 255 characters")
        String reason
) {
}
