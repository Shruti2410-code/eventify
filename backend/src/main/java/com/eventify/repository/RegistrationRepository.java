package com.eventify.repository;

import com.eventify.entity.Registration;
import com.eventify.entity.RegistrationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

/**
 * Spring Data repository for {@link Registration} (PRD §5.7).
 */
@Repository
public interface RegistrationRepository extends JpaRepository<Registration, Long> {

    Optional<Registration> findByEventIdAndUserId(Long eventId, Long userId);

    long countByEventIdAndStatus(Long eventId, RegistrationStatus status);

    Page<Registration> findAllByUserIdAndStatus(Long userId, RegistrationStatus status, Pageable pageable);

    Page<Registration> findAllByUserId(Long userId, Pageable pageable);

    Page<Registration> findAllByEventId(Long eventId, Pageable pageable);

    /**
     * Checks whether the user has a REGISTERED registration for any event
     * whose [start, end) overlaps [start, end).
     * Used for student schedule clash detection (PRD §6.3.3).
     */
    @Query("SELECT COUNT(r) > 0 FROM Registration r " +
           "JOIN r.event e " +
           "WHERE r.user.id = :userId " +
           "AND r.status = :status " +
           "AND r.event.id <> :excludeEventId " +
           "AND e.startTime < :end AND e.endTime > :start")
    boolean existsStudentScheduleConflict(@Param("userId") Long userId,
                                          @Param("status") RegistrationStatus status,
                                          @Param("start") Instant start,
                                          @Param("end") Instant end,
                                          @Param("excludeEventId") Long excludeEventId);
}
