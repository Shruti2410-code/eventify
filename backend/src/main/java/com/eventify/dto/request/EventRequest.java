package com.eventify.dto.request;

import com.eventify.entity.EventCategory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Create/update request for an event (PRD §6.2, §8.4).
 */
public record EventRequest(

        @NotNull(message = "Club id is required")
        Long clubId,

        @NotBlank(message = "Title is required")
        @Size(max = 150, message = "Title must be at most 150 characters")
        String title,

        String description,

        @NotNull(message = "Category is required")
        EventCategory category,

        @NotNull(message = "Venue id is required")
        Long venueId,

        @NotNull(message = "Start time is required")
        Instant startTime,

        @NotNull(message = "End time is required")
        Instant endTime,

        @NotNull(message = "Registration deadline is required")
        Instant registrationDeadline,

        @NotNull(message = "Capacity is required")
        @Min(value = 1, message = "Capacity must be greater than 0")
        Integer capacity
) {
}
