package com.eventify.dto.request;

import com.eventify.entity.MemberRole;
import jakarta.validation.constraints.NotNull;

/**
 * Request body for {@code POST /api/clubs/{id}/members} (PRD §8.3).
 */
public record ClubMemberRequest(

        @NotNull(message = "User id is required")
        Long userId,

        @NotNull(message = "Member role is required")
        MemberRole memberRole
) {
}
