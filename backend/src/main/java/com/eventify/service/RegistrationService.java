package com.eventify.service;

import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.RegistrationDto;
import com.eventify.entity.Event;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Registration;
import com.eventify.entity.RegistrationStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.AlreadyRegisteredException;
import com.eventify.exception.EventFullException;
import com.eventify.exception.ForbiddenException;
import com.eventify.exception.NotFoundException;
import com.eventify.exception.NotRegisteredException;
import com.eventify.exception.RegistrationClosedException;
import com.eventify.exception.StudentScheduleConflictException;
import com.eventify.repository.EventRepository;
import com.eventify.repository.RegistrationRepository;
import com.eventify.util.PageableUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/**
 * Student registration rules (PRD §6.3.3, §6.4, §8.3 — Registrations).
 */
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id", "status", "registeredAt"
    );
    private static final Sort MY_DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "registeredAt");
    private static final Sort EVENT_DEFAULT_SORT = Sort.by(Sort.Direction.ASC, "registeredAt");

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final CurrentUserService currentUserService;
    private final ClubAccessService clubAccessService;
    private final RegistrationMapper registrationMapper;

    /**
     * Registers the current student. The event row is locked with PESSIMISTIC_WRITE
     * so concurrent registrations cannot overbook capacity (PRD §6.4).
     */
    @Transactional
    public RegistrationDto register(Long eventId) {
        User currentUser = requireStudent();
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found: " + eventId));

        Instant now = Instant.now();
        assertRegistrationOpen(event, now);

        Optional<Registration> existing =
                registrationRepository.findByEventIdAndUserId(eventId, currentUser.getId());

        if (existing.isPresent()
                && existing.get().getStatus() == RegistrationStatus.REGISTERED) {
            throw new AlreadyRegisteredException();
        }

        long registeredCount = registrationRepository.countByEventIdAndStatus(
                eventId, RegistrationStatus.REGISTERED);
        if (registeredCount >= event.getCapacity()) {
            throw new EventFullException();
        }

        if (registrationRepository.existsStudentScheduleConflict(
                currentUser.getId(), RegistrationStatus.REGISTERED,
                event.getStartTime(), event.getEndTime(), eventId)) {
            throw new StudentScheduleConflictException();
        }

        Registration registration = existing.orElseGet(Registration::new);
        if (registration.getId() == null) {
            registration.setEvent(event);
            registration.setUser(currentUser);
        }
        registration.setStatus(RegistrationStatus.REGISTERED);
        registration.setRegisteredAt(now);
        registration.setCancelledAt(null);

        return registrationMapper.toDto(registrationRepository.save(registration));
    }

    /**
     * Cancels the current student's registration. Cancelling is allowed until
     * the event's start time (PRD §6.4).
     */
    @Transactional
    public RegistrationDto cancel(Long eventId) {
        User currentUser = requireStudent();
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found: " + eventId));

        Registration registration = registrationRepository
                .findByEventIdAndUserId(eventId, currentUser.getId())
                .filter(found -> found.getStatus() == RegistrationStatus.REGISTERED)
                .orElseThrow(NotRegisteredException::new);

        Instant now = Instant.now();
        if (!now.isBefore(event.getStartTime())) {
            throw new RegistrationClosedException(
                    "Registration can no longer be cancelled after the event has started");
        }

        registration.setStatus(RegistrationStatus.CANCELLED);
        registration.setCancelledAt(now);

        return registrationMapper.toDto(registrationRepository.save(registration));
    }

    @Transactional(readOnly = true)
    public PageResponse<RegistrationDto> myRegistrations(RegistrationStatus status,
                                                         Pageable pageable) {
        User currentUser = requireStudent();
        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, MY_DEFAULT_SORT);

        Page<Registration> registrations = status == null
                ? registrationRepository.findAllByUserId(currentUser.getId(), effectivePageable)
                : registrationRepository.findAllByUserIdAndStatus(
                        currentUser.getId(), status, effectivePageable);

        return PageResponse.from(registrations.map(registrationMapper::toDto));
    }

    @Transactional(readOnly = true)
    public PageResponse<RegistrationDto> listEventRegistrations(Long eventId,
                                                                Pageable pageable) {
        User currentUser = currentUserService.getCurrentUser();
        if (currentUser.getRole() != Role.SUPER_ADMIN
                && currentUser.getRole() != Role.CLUB_ADMIN) {
            throw new ForbiddenException(
                    "Only club admins and super admins can view event registrations");
        }

        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found: " + eventId));
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, EVENT_DEFAULT_SORT);

        Page<Registration> registrations = registrationRepository.findAllByEventId(
                eventId, effectivePageable);

        return PageResponse.from(registrations.map(registrationMapper::toDto));
    }

    private User requireStudent() {
        User currentUser = currentUserService.getCurrentUser();
        if (currentUser.getRole() != Role.STUDENT) {
            throw new ForbiddenException("Only students can register for events");
        }
        return currentUser;
    }

    private void assertRegistrationOpen(Event event, Instant now) {
        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new RegistrationClosedException("Event is not open for registration");
        }
        if (!now.isBefore(event.getRegistrationDeadline())) {
            throw new RegistrationClosedException("The registration deadline has passed");
        }
        if (!now.isBefore(event.getStartTime())) {
            throw new RegistrationClosedException("The event has already started");
        }
    }
}
