package com.eventify.dto.request;

import com.eventify.entity.Role;
import jakarta.validation.constraints.NotNull;

/**
 * Request body for {@code PATCH /api/users/{id}/role} (PRD §8.3).
 */
public record RoleUpdateRequest(

        @NotNull(message = "Role is required")
        Role role
) {
}
