package com.eventify.repository;

import com.eventify.entity.Club;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data repository for {@link Club} (PRD §5.2).
 */
@Repository
public interface ClubRepository extends JpaRepository<Club, Long> {

    List<Club> findAllByActiveTrue();

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);
}
