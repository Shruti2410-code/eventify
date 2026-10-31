package com.eventify.repository;

import com.eventify.entity.Attendance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for {@link Attendance} (PRD §5.8).
 */
@Repository
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    Optional<Attendance> findByEventIdAndUserId(Long eventId, Long userId);

    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    long countByEventId(Long eventId);

    Page<Attendance> findAllByEventId(Long eventId, Pageable pageable);

    List<Attendance> findAllByEventIdOrderByMarkedAtAsc(Long eventId);

    Page<Attendance> findAllByUserId(Long userId, Pageable pageable);
}
