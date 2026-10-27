package com.eventify.repository;

import com.eventify.entity.Role;
import com.eventify.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data repository for {@link User} (PRD §5.1).
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByRollNumber(String rollNumber);

    Page<User> findByRole(Role role, Pageable pageable);

    @Query("""
            SELECT u FROM User u
            WHERE LOWER(u.name) LIKE :q
               OR LOWER(u.email) LIKE :q
               OR LOWER(u.rollNumber) LIKE :q
            """)
    Page<User> searchByQuery(@Param("q") String q, Pageable pageable);

    @Query("""
            SELECT u FROM User u
            WHERE u.role = :role
              AND (LOWER(u.name) LIKE :q
                   OR LOWER(u.email) LIKE :q
                   OR LOWER(u.rollNumber) LIKE :q)
            """)
    Page<User> searchByRoleAndQuery(@Param("role") Role role,
                                    @Param("q") String q,
                                    Pageable pageable);
}
