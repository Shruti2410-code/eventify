package com.eventify.config;

import com.eventify.entity.Club;
import com.eventify.entity.ClubMember;
import com.eventify.entity.MemberRole;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.entity.Venue;
import com.eventify.repository.ClubMemberRepository;
import com.eventify.repository.ClubRepository;
import com.eventify.repository.UserRepository;
import com.eventify.repository.VenueRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.CommandLineRunner;

/**
 * Dev-only seed data (PRD §9.4). Runs only with the {@code dev} profile and
 * is idempotent: existing users, clubs, venues and memberships are left alone.
 *
 * <p>All seeded accounts share the password from {@code eventify.seed.password}
 * in {@code application-dev.yml}. No password hashes are stored in SQL.
 */
@Component
@Profile("dev")
@Slf4j
public class DevDataSeeder implements CommandLineRunner {

    private static final String ADMIN_EMAIL = "admin@eventify.local";
    private static final String CLUB_ADMIN_EMAIL = "clubadmin@eventify.local";
    private static final String STUDENT_ONE_EMAIL = "student1@eventify.local";
    private static final String STUDENT_TWO_EMAIL = "student2@eventify.local";

    private static final String TECH_CLUB_NAME = "Tech Club";
    private static final String CULTURAL_CLUB_NAME = "Cultural Club";

    private final UserRepository userRepository;
    private final ClubRepository clubRepository;
    private final VenueRepository venueRepository;
    private final ClubMemberRepository clubMemberRepository;
    private final PasswordEncoder passwordEncoder;
    private final String seedPassword;

    public DevDataSeeder(UserRepository userRepository,
                         ClubRepository clubRepository,
                         VenueRepository venueRepository,
                         ClubMemberRepository clubMemberRepository,
                         PasswordEncoder passwordEncoder,
                         @Value("${eventify.seed.password}") String seedPassword) {
        this.userRepository = userRepository;
        this.clubRepository = clubRepository;
        this.venueRepository = venueRepository;
        this.clubMemberRepository = clubMemberRepository;
        this.passwordEncoder = passwordEncoder;
        this.seedPassword = seedPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        findOrCreateUser("Super Admin", ADMIN_EMAIL, Role.SUPER_ADMIN, null, null, null);
        findOrCreateUser("Club Admin", CLUB_ADMIN_EMAIL, Role.CLUB_ADMIN, null, null, null);
        findOrCreateUser("Student One", STUDENT_ONE_EMAIL, Role.STUDENT,
                "STUDENT001", "Computer Science", (byte) 2);
        findOrCreateUser("Student Two", STUDENT_TWO_EMAIL, Role.STUDENT,
                "STUDENT002", "Computer Science", (byte) 3);

        Club techClub = findOrCreateClub(TECH_CLUB_NAME,
                "Technology, coding and innovation society");
        findOrCreateClub(CULTURAL_CLUB_NAME,
                "Music, dance and cultural events society");

        findOrCreateVenue("Seminar Hall A", "Main Building", 100,
                "Air-conditioned seminar hall");
        findOrCreateVenue("Main Auditorium", "Admin Block", 250,
                "Auditorium with stage and projector");
        findOrCreateVenue("Open Air Theatre", "Campus Grounds", 500,
                "Open-air amphitheatre");

        ensureClubAdminMembership(techClub);
    }

    private User findOrCreateUser(String name,
                                  String email,
                                  Role role,
                                  String rollNumber,
                                  String department,
                                  Byte yearOfStudy) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User user = new User();
            user.setName(name);
            user.setEmail(email);
            user.setPasswordHash(passwordEncoder.encode(seedPassword));
            user.setRole(role);
            user.setRollNumber(rollNumber);
            user.setDepartment(department);
            user.setYearOfStudy(yearOfStudy);
            user.setActive(true);
            User saved = userRepository.save(user);
            log.info("Seeded {} user {}", role, email);
            return saved;
        });
    }

    private Club findOrCreateClub(String name, String description) {
        return clubRepository.findAll().stream()
                .filter(club -> name.equals(club.getName()))
                .findFirst()
                .orElseGet(() -> {
                    Club club = new Club();
                    club.setName(name);
                    club.setDescription(description);
                    club.setActive(true);
                    Club saved = clubRepository.save(club);
                    log.info("Seeded club {}", name);
                    return saved;
                });
    }

    private Venue findOrCreateVenue(String name, String building, int capacity, String description) {
        return venueRepository.findAll().stream()
                .filter(venue -> name.equals(venue.getName()))
                .findFirst()
                .orElseGet(() -> {
                    Venue venue = new Venue();
                    venue.setName(name);
                    venue.setBuilding(building);
                    venue.setCapacity(capacity);
                    venue.setDescription(description);
                    venue.setActive(true);
                    Venue saved = venueRepository.save(venue);
                    log.info("Seeded venue {} (capacity {})", name, capacity);
                    return saved;
                });
    }

    private void ensureClubAdminMembership(Club club) {
        User clubAdmin = userRepository.findByEmail(CLUB_ADMIN_EMAIL).orElse(null);
        if (clubAdmin == null) {
            return;
        }
        if (!clubMemberRepository.existsByClubIdAndUserId(club.getId(), clubAdmin.getId())) {
            ClubMember membership = new ClubMember();
            membership.setClub(club);
            membership.setUser(clubAdmin);
            membership.setMemberRole(MemberRole.ADMIN);
            clubMemberRepository.save(membership);
            log.info("Seeded club admin membership for {} in {}", CLUB_ADMIN_EMAIL, club.getName());
        }
    }
}
