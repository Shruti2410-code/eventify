package com.eventify.repository;

import com.eventify.entity.Club;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for {@link Club} (PRD §5.2).
 */
@Repository
public interface ClubRepository extends JpaRepository<Club, Long> {

    List<Club> findAllByActiveTrue();

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);

    /**
     * Loads the club row with a pessimistic write lock. Club conflict detection
     * takes this lock so concurrent publishes of overlapping events in the same
     * club cannot both pass their checks (PRD §6.3, §7.1).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Club c WHERE c.id = :id")
    Optional<Club> findByIdForUpdate(@Param("id") Long id);
}
