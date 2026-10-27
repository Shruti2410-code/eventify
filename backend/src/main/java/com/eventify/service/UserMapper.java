package com.eventify.service;

import com.eventify.dto.response.UserDto;
import com.eventify.entity.ClubMember;
import com.eventify.entity.User;
import com.eventify.repository.ClubMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Maps {@link User} entities to {@link UserDto} responses (PRD §8.4).
 * Club memberships are loaded from {@code club_members}.
 */
@Component
@RequiredArgsConstructor
public class UserMapper {

    private final ClubMemberRepository clubMemberRepository;

    public UserDto toDto(User user) {
        List<UserDto.ClubMembership> clubs = clubMemberRepository.findAllByUserId(user.getId())
                .stream()
                .map(this::toMembership)
                .toList();

        return new UserDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getRollNumber(),
                user.getDepartment(),
                user.getYearOfStudy() == null ? null : user.getYearOfStudy().intValue(),
                user.isActive(),
                clubs
        );
    }

    private UserDto.ClubMembership toMembership(ClubMember clubMember) {
        return new UserDto.ClubMembership(
                clubMember.getClub().getId(),
                clubMember.getClub().getName(),
                clubMember.getMemberRole()
        );
    }
}
