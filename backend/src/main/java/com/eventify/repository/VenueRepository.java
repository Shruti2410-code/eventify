package com.eventify.repository;

import com.eventify.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data repository for {@link Venue} (PRD §5.4).
 */
@Repository
public interface VenueRepository extends JpaRepository<Venue, Long> {

    List<Venue> findAllByActiveTrue();

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);
}
