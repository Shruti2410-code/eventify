package com.eventify.service;

import com.eventify.dto.request.ClubMemberRequest;
import com.eventify.dto.request.ClubRequest;
import com.eventify.dto.response.ClubDto;
import com.eventify.dto.response.UserDto;
import com.eventify.entity.Club;
import com.eventify.entity.ClubMember;
import com.eventify.entity.User;
import com.eventify.exception.BadRequestException;
import com.eventify.exception.NotFoundException;
import com.eventify.repository.ClubMemberRepository;
import com.eventify.repository.ClubRepository;
import com.eventify.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;

/**
 * Club and club-membership logic (PRD §8.3 — Clubs, §4 ownership rules).
 */
@Service
@RequiredArgsConstructor
public class ClubService {

    private final ClubRepository clubRepository;
    private final ClubMemberRepository clubMemberRepository;
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final ClubMapper clubMapper;
    private final ClubAccessService clubAccessService;
    private final CurrentUserService currentUserService;

    @Transactional(readOnly = true)
    public List<ClubDto> list() {
        return clubRepository.findAllByActiveTrue().stream()
                .sorted(Comparator.comparing(Club::getName))
                .map(clubMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public ClubDto get(Long id) {
        return clubMapper.toDto(findClub(id));
    }

    @Transactional
    public ClubDto create(ClubRequest request) {
        String name = request.name().trim();
        if (clubRepository.existsByName(name)) {
            throw new BadRequestException("A club with this name already exists");
        }

        Club club = new Club();
        club.setName(name);
        club.setDescription(normalizeNullable(request.description()));
        club.setActive(true);

        return clubMapper.toDto(clubRepository.save(club));
    }

    @Transactional
    public ClubDto update(Long id, ClubRequest request) {
        Club club = findClub(id);
        String name = request.name().trim();

        if (!club.getName().equals(name) && clubRepository.existsByNameAndIdNot(name, id)) {
            throw new BadRequestException("A club with this name already exists");
        }

        club.setName(name);
        club.setDescription(normalizeNullable(request.description()));

        return clubMapper.toDto(club);
    }

    @Transactional
    public ClubDto updateActive(Long id, boolean active) {
        Club club = findClub(id);
        club.setActive(active);
        return clubMapper.toDto(club);
    }

    @Transactional(readOnly = true)
    public List<UserDto> listMembers(Long clubId) {
        Club club = findClub(clubId);
        User currentUser = currentUserService.getCurrentUser();
        clubAccessService.assertCanManage(currentUser, club.getId());

        return clubMemberRepository.findAllByClubId(clubId).stream()
                .map(ClubMember::getUser)
                .sorted(Comparator.comparing(User::getName))
                .map(userMapper::toDto)
                .toList();
    }

    @Transactional
    public UserDto addMember(Long clubId, ClubMemberRequest request) {
        Club club = findClub(clubId);
        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> new NotFoundException("User not found: " + request.userId()));

        if (clubMemberRepository.existsByClubIdAndUserId(clubId, user.getId())) {
            throw new BadRequestException("User is already a member of this club");
        }

        ClubMember membership = new ClubMember();
        membership.setClub(club);
        membership.setUser(user);
        membership.setMemberRole(request.memberRole());
        clubMemberRepository.save(membership);

        return userMapper.toDto(user);
    }

    @Transactional
    public void removeMember(Long clubId, Long userId) {
        Club club = findClub(clubId);
        if (!clubMemberRepository.existsByClubIdAndUserId(clubId, userId)) {
            throw new NotFoundException("Club member not found");
        }
        clubMemberRepository.deleteByClubIdAndUserId(club.getId(), userId);
    }

    private Club findClub(Long id) {
        return clubRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Club not found: " + id));
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
