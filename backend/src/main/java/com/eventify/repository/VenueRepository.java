package com.eventify.repository;

import com.eventify.entity.Venue;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for {@link Venue} (PRD §5.4).
 */
@Repository
public interface VenueRepository extends JpaRepository<Venue, Long> {

    List<Venue> findAllByActiveTrue();

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);

    /**
     * Loads the venue row with a pessimistic write lock. Conflict detection takes
     * this lock before checking bookings, serialising concurrent publishes and
     * updates for the same venue (PRD §6.3, §7.1).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Venue v WHERE v.id = :id")
    Optional<Venue> findByIdForUpdate(@Param("id") Long id);
}
