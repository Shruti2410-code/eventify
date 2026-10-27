package com.eventify.dto.response;

import com.eventify.entity.MemberRole;
import com.eventify.entity.Role;

import java.util.List;

/**
 * User representation returned by the API (PRD §8.4).
 * Never exposes the password hash.
 */
public record UserDto(
        Long id,
        String name,
        String email,
        Role role,
        String rollNumber,
        String department,
        Integer yearOfStudy,
        boolean active,
        List<ClubMembership> clubs
) {

    /**
     * A user's membership in a club (PRD §8.4: clubId, clubName, memberRole).
     */
    public record ClubMembership(
            Long clubId,
            String clubName,
            MemberRole memberRole
    ) {
    }
}
