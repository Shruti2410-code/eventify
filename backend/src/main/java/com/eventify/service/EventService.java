package com.eventify.service;

import com.eventify.dto.request.EventRequest;
import com.eventify.dto.response.EventDto;
import com.eventify.dto.response.PageResponse;
import com.eventify.entity.BookingStatus;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.entity.Venue;
import com.eventify.entity.VenueBooking;
import com.eventify.exception.BadRequestException;
import com.eventify.exception.ForbiddenException;
import com.eventify.exception.InvalidEventStateException;
import com.eventify.exception.NotFoundException;
import com.eventify.repository.ClubRepository;
import com.eventify.repository.EventRepository;
import com.eventify.repository.VenueBookingRepository;
import com.eventify.repository.VenueRepository;
import com.eventify.util.PageableUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Event CRUD, validation, lifecycle and club-ownership logic
 * (PRD §4, §6.1, §6.2, §8.3 — Events).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EventService {

    private static final List<EventStatus> PUBLIC_STATUSES =
            List.of(EventStatus.PUBLISHED, EventStatus.COMPLETED);

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id", "title", "category", "startTime", "endTime", "registrationDeadline",
            "capacity", "status", "createdAt", "updatedAt"
    );

    private static final Sort PUBLIC_DEFAULT_SORT = Sort.by(Sort.Direction.ASC, "startTime");
    private static final Sort MANAGE_DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");

    private final EventRepository eventRepository;
    private final ClubRepository clubRepository;
    private final VenueRepository venueRepository;
    private final VenueBookingRepository venueBookingRepository;
    private final ConflictService conflictService;
    private final ClubAccessService clubAccessService;
    private final CurrentUserService currentUserService;
    private final EventMapper eventMapper;

    // ------------------------------------------------------------------ //
    //  Queries                                                            //
    // ------------------------------------------------------------------ //

    @Transactional(readOnly = true)
    public PageResponse<EventDto> listPublic(String q, Long clubId, EventCategory category,
                                             Long venueId, Instant from, Instant to,
                                             boolean upcoming, Pageable pageable) {
        User currentUser = currentUserService.getCurrentUser();
        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, PUBLIC_DEFAULT_SORT);

        String pattern = StringUtils.hasText(q)
                ? "%" + q.trim().toLowerCase(Locale.ROOT) + "%"
                : null;

        Page<Event> events = eventRepository.searchPublic(
                PUBLIC_STATUSES, pattern, clubId, category, venueId,
                from, to, upcoming, Instant.now(), effectivePageable);

        return PageResponse.from(events.map(event -> eventMapper.toDto(event, currentUser)));
    }

    @Transactional(readOnly = true)
    public PageResponse<EventDto> listManage(EventStatus status, Long clubId, Pageable pageable) {
        User currentUser = currentUserService.getCurrentUser();
        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, MANAGE_DEFAULT_SORT);

        Page<Event> events;
        if (currentUser.getRole() == Role.SUPER_ADMIN) {
            events = eventRepository.searchManage(
                    true, List.of(-1L), status, clubId, effectivePageable);
        } else if (currentUser.getRole() == Role.CLUB_ADMIN) {
            List<Long> managedClubIds = clubAccessService.managedClubIds(currentUser);
            if (clubId != null && !managedClubIds.contains(clubId)) {
                throw new ForbiddenException("You can only manage events for your own clubs");
            }
            if (managedClubIds.isEmpty()) {
                return PageResponse.from(Page.empty(effectivePageable));
            }
            events = eventRepository.searchManage(
                    false, managedClubIds, status, clubId, effectivePageable);
        } else {
            throw new ForbiddenException("Only club admins and super admins can manage events");
        }

        return PageResponse.from(events.map(event -> eventMapper.toDto(event, currentUser)));
    }

    @Transactional(readOnly = true)
    public EventDto get(Long id) {
        Event event = findEvent(id);
        User currentUser = currentUserService.getCurrentUser();

        if (!canView(event, currentUser)) {
            // Students (and non-owning club admins) must not learn that a draft exists.
            throw new NotFoundException("Event not found: " + id);
        }

        return eventMapper.toDto(event, currentUser);
    }

    // ------------------------------------------------------------------ //
    //  Commands                                                           //
    // ------------------------------------------------------------------ //

    @Transactional
    public EventDto create(EventRequest request) {
        User currentUser = currentUserService.getCurrentUser();
        Club club = findClub(request.clubId());
        Venue venue = findVenue(request.venueId());

        clubAccessService.assertCanManage(currentUser, club.getId());
        validateEventData(request, club, venue, true);

        Event event = new Event();
        applyRequest(event, request, club, venue);
        event.setStatus(EventStatus.DRAFT);
        event.setCreatedBy(currentUser);

        return eventMapper.toDto(eventRepository.save(event), currentUser);
    }

    @Transactional
    public EventDto update(Long id, EventRequest request) {
        Event event = findEvent(id);
        User currentUser = currentUserService.getCurrentUser();
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() == EventStatus.CANCELLED
                || event.getStatus() == EventStatus.COMPLETED) {
            throw new InvalidEventStateException(
                    "Only DRAFT or PUBLISHED events can be edited");
        }

        if (event.getStatus() == EventStatus.PUBLISHED
                && !event.getClub().getId().equals(request.clubId())) {
            throw new BadRequestException("A published event's club cannot be changed");
        }

        Club club = findClub(request.clubId());
        Venue venue = findVenue(request.venueId());
        if (!event.getClub().getId().equals(club.getId())) {
            clubAccessService.assertCanManage(currentUser, club.getId());
        }

        validateEventData(request, club, venue, false);

        // Run conflict checks against the requested values before mutating the
        // managed event. This keeps the persistence context clean while the
        // locking overlap queries execute (see ConflictServiceImpl).
        boolean wasPublished = event.getStatus() == EventStatus.PUBLISHED;
        if (wasPublished) {
            assertNoConflicts(club.getId(), venue.getId(),
                    request.startTime(), request.endTime(), event.getId());
        }

        applyRequest(event, request, club, venue);

        if (wasPublished) {
            upsertBooking(event, venue, event.getStartTime(), event.getEndTime());
        }

        return eventMapper.toDto(eventRepository.save(event), currentUser);
    }

    @Transactional
    public void delete(Long id) {
        Event event = findEvent(id);
        User currentUser = currentUserService.getCurrentUser();
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() != EventStatus.DRAFT) {
            throw new InvalidEventStateException("Only DRAFT events can be deleted");
        }

        eventRepository.delete(event);
    }

    @Transactional
    public EventDto publish(Long id) {
        Event event = findEvent(id);
        User currentUser = currentUserService.getCurrentUser();
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() != EventStatus.DRAFT) {
            throw new InvalidEventStateException("Only DRAFT events can be published");
        }

        EventRequest request = toRequest(event);
        validateEventData(request, event.getClub(), event.getVenue(), true);

        assertNoConflicts(event.getClub().getId(), event.getVenue().getId(),
                event.getStartTime(), event.getEndTime(), event.getId());
        upsertBooking(event, event.getVenue(), event.getStartTime(), event.getEndTime());
        event.setStatus(EventStatus.PUBLISHED);

        return eventMapper.toDto(eventRepository.save(event), currentUser);
    }

    @Transactional
    public EventDto cancel(Long id, String reason) {
        Event event = findEvent(id);
        User currentUser = currentUserService.getCurrentUser();
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new InvalidEventStateException("Only PUBLISHED events can be cancelled");
        }

        event.setStatus(EventStatus.CANCELLED);
        eventRepository.save(event);

        venueBookingRepository.findByEventId(event.getId()).ifPresent(booking -> {
            booking.setStatus(BookingStatus.CANCELLED);
            venueBookingRepository.save(booking);
        });

        if (StringUtils.hasText(reason)) {
            log.debug("Event {} cancelled with reason: {}", id, reason);
        }

        return eventMapper.toDto(event, currentUser);
    }

    @Transactional
    public EventDto complete(Long id) {
        Event event = findEvent(id);
        User currentUser = currentUserService.getCurrentUser();
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new InvalidEventStateException("Only PUBLISHED events can be completed");
        }
        if (Instant.now().isBefore(event.getStartTime())) {
            throw new BadRequestException("An event cannot be completed before its start time");
        }

        event.setStatus(EventStatus.COMPLETED);
        return eventMapper.toDto(eventRepository.save(event), currentUser);
    }

    // ------------------------------------------------------------------ //
    //  Helpers                                                            //
    // ------------------------------------------------------------------ //

    private void validateEventData(EventRequest request, Club club, Venue venue,
                                   boolean requireFutureStart) {
        if (request.startTime() == null || request.endTime() == null
                || request.registrationDeadline() == null) {
            throw new BadRequestException(
                    "Start time, end time and registration deadline are required");
        }
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BadRequestException("End time must be after start time");
        }
        if (Duration.between(request.startTime(), request.endTime())
                .compareTo(Duration.ofMinutes(15)) < 0) {
            throw new BadRequestException("An event must last at least 15 minutes");
        }
        if (requireFutureStart && !request.startTime().isAfter(Instant.now())) {
            throw new BadRequestException("Start time must be in the future");
        }
        if (request.registrationDeadline().isAfter(request.startTime())) {
            throw new BadRequestException(
                    "Registration deadline must be on or before the start time");
        }
        if (request.capacity() == null || request.capacity() <= 0) {
            throw new BadRequestException("Capacity must be greater than 0");
        }
        if (request.capacity() > venue.getCapacity()) {
            throw new BadRequestException(
                    "Capacity cannot exceed the venue capacity of " + venue.getCapacity());
        }
        if (!venue.isActive()) {
            throw new BadRequestException("The selected venue is not active");
        }
        if (!club.isActive()) {
            throw new BadRequestException("The selected club is not active");
        }
    }

    private void applyRequest(Event event, EventRequest request, Club club, Venue venue) {
        event.setClub(club);
        event.setTitle(request.title().trim());
        event.setDescription(StringUtils.hasText(request.description())
                ? request.description().trim()
                : null);
        event.setCategory(request.category());
        event.setVenue(venue);
        event.setStartTime(request.startTime());
        event.setEndTime(request.endTime());
        event.setRegistrationDeadline(request.registrationDeadline());
        event.setCapacity(request.capacity());
    }

    private void assertNoConflicts(Long clubId, Long venueId, Instant start, Instant end,
                                   Long excludeEventId) {
        // Venue first, then club: ConflictServiceImpl relies on this consistent
        // lock order to avoid deadlocks between concurrent publishers.
        conflictService.assertVenueAvailable(venueId, start, end, excludeEventId);
        conflictService.assertClubFree(clubId, start, end, excludeEventId);
    }

    private VenueBooking upsertBooking(Event event, Venue venue, Instant start, Instant end) {
        VenueBooking booking = venueBookingRepository.findByEventId(event.getId())
                .orElseGet(() -> {
                    VenueBooking created = new VenueBooking();
                    created.setEvent(event);
                    return created;
                });

        booking.setVenue(venue);
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setStatus(BookingStatus.ACTIVE);

        return venueBookingRepository.save(booking);
    }

    private boolean canView(Event event, User user) {
        if (user.getRole() == Role.SUPER_ADMIN) {
            return true;
        }
        if (user.getRole() == Role.CLUB_ADMIN
                && clubAccessService.isAdminOfClub(user, event.getClub().getId())) {
            return true;
        }
        return event.getStatus() == EventStatus.PUBLISHED
                || event.getStatus() == EventStatus.COMPLETED;
    }

    private EventRequest toRequest(Event event) {
        return new EventRequest(
                event.getClub().getId(),
                event.getTitle(),
                event.getDescription(),
                event.getCategory(),
                event.getVenue().getId(),
                event.getStartTime(),
                event.getEndTime(),
                event.getRegistrationDeadline(),
                event.getCapacity()
        );
    }

    private Event findEvent(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Event not found: " + id));
    }

    private Club findClub(Long id) {
        return clubRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Club not found: " + id));
    }

    private Venue findVenue(Long id) {
        return venueRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Venue not found: " + id));
    }
}
