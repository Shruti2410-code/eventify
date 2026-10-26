package com.eventify.repository;

import com.eventify.entity.ClubMember;
import com.eventify.entity.MemberRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for {@link ClubMember} (PRD §5.3).
 */
@Repository
public interface ClubMemberRepository extends JpaRepository<ClubMember, Long> {

    List<ClubMember> findAllByClubId(Long clubId);

    List<ClubMember> findAllByUserId(Long userId);

    Optional<ClubMember> findByClubIdAndUserId(Long clubId, Long userId);

    boolean existsByClubIdAndUserId(Long clubId, Long userId);

    /**
     * Returns true if the given user is an ADMIN member of the given club.
     * Used for club-ownership checks in the service layer (PRD §4).
     */
    boolean existsByClubIdAndUserIdAndMemberRole(Long clubId, Long userId, MemberRole memberRole);

    void deleteByClubIdAndUserId(Long clubId, Long userId);
}
