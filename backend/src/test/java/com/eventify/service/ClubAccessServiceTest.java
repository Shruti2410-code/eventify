package com.eventify.service;

import com.eventify.entity.Club;
import com.eventify.entity.ClubMember;
import com.eventify.entity.MemberRole;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.ForbiddenException;
import com.eventify.repository.ClubMemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests for service-layer club ownership (PRD §4, §5.3).
 */
@ExtendWith(MockitoExtension.class)
class ClubAccessServiceTest {

    @Mock
    private ClubMemberRepository clubMemberRepository;

    @InjectMocks
    private ClubAccessService clubAccessService;

    @Test
    void superAdminCanManageEveryClub() {
        User superAdmin = user(1L, Role.SUPER_ADMIN);

        assertThat(clubAccessService.isAdminOfClub(superAdmin, 10L)).isTrue();
        clubAccessService.assertCanManage(superAdmin, 10L);

        verifyNoInteractions(clubMemberRepository);
    }

    @Test
    void clubAdminCanManageOnlyClubsWhereTheyAreAdminMember() {
        User clubAdmin = user(2L, Role.CLUB_ADMIN);
        when(clubMemberRepository.existsByClubIdAndUserIdAndMemberRole(
                10L, 2L, MemberRole.ADMIN)).thenReturn(true);

        assertThat(clubAccessService.isAdminOfClub(clubAdmin, 10L)).isTrue();
        clubAccessService.assertCanManage(clubAdmin, 10L);
    }

    @Test
    void clubAdminCannotManageClubWhereTheyAreOnlyMember() {
        User clubAdmin = user(2L, Role.CLUB_ADMIN);
        when(clubMemberRepository.existsByClubIdAndUserIdAndMemberRole(
                10L, 2L, MemberRole.ADMIN)).thenReturn(false);

        assertThatThrownBy(() -> clubAccessService.assertCanManage(clubAdmin, 10L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void clubAdminCannotManageClubWithoutMembership() {
        User clubAdmin = user(2L, Role.CLUB_ADMIN);
        when(clubMemberRepository.existsByClubIdAndUserIdAndMemberRole(
                99L, 2L, MemberRole.ADMIN)).thenReturn(false);

        assertThat(clubAccessService.isAdminOfClub(clubAdmin, 99L)).isFalse();
    }

    @Test
    void studentCannotManageAnyClub() {
        User student = user(7L, Role.STUDENT);

        assertThat(clubAccessService.isAdminOfClub(student, 10L)).isFalse();
        assertThatThrownBy(() -> clubAccessService.assertCanManage(student, 10L))
                .isInstanceOf(ForbiddenException.class);

        verifyNoInteractions(clubMemberRepository);
    }

    @Test
    void managedClubIdsIncludesOnlyAdminMemberships() {
        User clubAdmin = user(2L, Role.CLUB_ADMIN);
        Club first = club(10L);
        Club second = club(11L);

        ClubMember adminMembership = membership(first, clubAdmin, MemberRole.ADMIN);
        ClubMember memberMembership = membership(second, clubAdmin, MemberRole.MEMBER);

        when(clubMemberRepository.findAllByUserId(2L))
                .thenReturn(List.of(adminMembership, memberMembership));

        assertThat(clubAccessService.managedClubIds(clubAdmin)).containsExactly(10L);
    }

    private User user(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setName("User " + id);
        user.setEmail("user" + id + "@example.com");
        user.setPasswordHash("hash");
        user.setRole(role);
        user.setActive(true);
        return user;
    }

    private Club club(Long id) {
        Club club = new Club();
        club.setId(id);
        club.setName("Club " + id);
        club.setActive(true);
        return club;
    }

    private ClubMember membership(Club club, User user, MemberRole role) {
        ClubMember member = new ClubMember();
        member.setClub(club);
        member.setUser(user);
        member.setMemberRole(role);
        return member;
    }
}
