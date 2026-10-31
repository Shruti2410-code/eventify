package com.eventify.service;

import com.eventify.entity.MemberRole;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.ForbiddenException;
import com.eventify.repository.ClubMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Club-ownership checks enforced in the service layer (PRD §4, §5.3).
 *
 * <p>A CLUB_ADMIN may manage an event only when they are an {@code ADMIN}
 * member of that club. A SUPER_ADMIN may manage every club.
 */
@Service
@RequiredArgsConstructor
public class ClubAccessService {

    private final ClubMemberRepository clubMemberRepository;

    public boolean isAdminOfClub(User user, Long clubId) {
        if (user.getRole() == Role.SUPER_ADMIN) {
            return true;
        }
        if (user.getRole() != Role.CLUB_ADMIN) {
            return false;
        }
        return clubMemberRepository.existsByClubIdAndUserIdAndMemberRole(
                clubId, user.getId(), MemberRole.ADMIN);
    }

    public void assertCanManage(User user, Long clubId) {
        if (!isAdminOfClub(user, clubId)) {
            throw new ForbiddenException("You can only manage events for clubs where you are an admin");
        }
    }

    /**
     * Club ids where the user is an ADMIN member. Only meaningful for CLUB_ADMIN;
     * SUPER_ADMIN sees every club and does not need a restriction list.
     */
    public List<Long> managedClubIds(User user) {
        if (user.getRole() != Role.CLUB_ADMIN) {
            return List.of();
        }
        return clubMemberRepository.findAllByUserId(user.getId()).stream()
                .filter(member -> member.getMemberRole() == MemberRole.ADMIN)
                .map(member -> member.getClub().getId())
                .distinct()
                .toList();
    }
}
