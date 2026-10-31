package com.eventify.service;

import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.RegistrationDto;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests for every registration rule in PRD §6.4.
 * No Spring context, no database.
 */
@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    private static final Long EVENT_ID = 100L;
    private static final Long STUDENT_ID = 7L;

    @Mock
    private EventRepository eventRepository;
    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private ClubAccessService clubAccessService;
    @Mock
    private RegistrationMapper registrationMapper;

    @InjectMocks
    private RegistrationService registrationService;

    // ------------------------------------------------------------------ //
    //  Register                                                           //
    // ------------------------------------------------------------------ //

    @Test
    void registerCreatesRegistrationForEligibleStudent() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = openEvent(50);
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatus(EVENT_ID, RegistrationStatus.REGISTERED))
                .thenReturn(0L);
        when(registrationRepository.existsStudentScheduleConflict(
                STUDENT_ID, RegistrationStatus.REGISTERED,
                event.getStartTime(), event.getEndTime(), EVENT_ID))
                .thenReturn(false);
        when(registrationRepository.save(any(Registration.class))).thenAnswer(invocation -> {
            Registration saved = invocation.getArgument(0);
            saved.setId(900L);
            return saved;
        });
        when(registrationMapper.toDto(any(Registration.class))).thenReturn(registrationDto());

        RegistrationDto result = registrationService.register(EVENT_ID);

        assertThat(result).isNotNull();
        ArgumentCaptor<Registration> captor = ArgumentCaptor.forClass(Registration.class);
        verify(registrationRepository).save(captor.capture());
        Registration saved = captor.getValue();
        assertThat(saved.getEvent()).isSameAs(event);
        assertThat(saved.getUser()).isSameAs(student);
        assertThat(saved.getStatus()).isEqualTo(RegistrationStatus.REGISTERED);
        assertThat(saved.getRegisteredAt()).isNotNull();
        assertThat(saved.getCancelledAt()).isNull();
        verify(eventRepository).findByIdForUpdate(EVENT_ID);
    }

    @Test
    void registerRejectsNonStudent() {
        when(currentUserService.getCurrentUser()).thenReturn(user(1L, Role.SUPER_ADMIN));

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(ForbiddenException.class);

        verify(eventRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void registerRejectsUnknownEvent() {
        when(currentUserService.getCurrentUser()).thenReturn(user(STUDENT_ID, Role.STUDENT));
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void registerRejectsEventThatIsNotPublished() {
        Event event = openEvent(50);
        event.setStatus(EventStatus.DRAFT);
        when(currentUserService.getCurrentUser()).thenReturn(user(STUDENT_ID, Role.STUDENT));
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(RegistrationClosedException.class)
                .hasMessageContaining("not open");

        verify(registrationRepository, never()).save(any(Registration.class));
    }

    @Test
    void registerRejectsRegistrationAfterDeadline() {
        Event event = openEvent(50);
        event.setRegistrationDeadline(Instant.now().minusSeconds(60));
        when(currentUserService.getCurrentUser()).thenReturn(user(STUDENT_ID, Role.STUDENT));
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(RegistrationClosedException.class)
                .hasMessageContaining("deadline");

        verify(registrationRepository, never()).save(any(Registration.class));
    }

    @Test
    void registerRejectsRegistrationAfterEventStart() {
        Event event = openEvent(50);
        event.setStartTime(Instant.now().minusSeconds(60));
        event.setEndTime(Instant.now().plusSeconds(3_600));
        // A deadline in the future isolates the start-time rule (the deadline rule runs first).
        event.setRegistrationDeadline(Instant.now().plusSeconds(600));
        when(currentUserService.getCurrentUser()).thenReturn(user(STUDENT_ID, Role.STUDENT));
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(RegistrationClosedException.class)
                .hasMessageContaining("already started");

        verify(registrationRepository, never()).save(any(Registration.class));
    }

    @Test
    void registerRejectsDuplicateRegistration() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = openEvent(50);
        Registration existing = registration(event, student, RegistrationStatus.REGISTERED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(AlreadyRegisteredException.class);

        verify(registrationRepository, never())
                .countByEventIdAndStatus(any(), any());
        verify(registrationRepository, never()).save(any(Registration.class));
    }

    @Test
    void registerRejectsFullEvent() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = openEvent(5);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatus(EVENT_ID, RegistrationStatus.REGISTERED))
                .thenReturn(5L);

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(EventFullException.class);

        verify(registrationRepository, never()).save(any(Registration.class));
    }

    @Test
    void registerRejectsOverlappingStudentSchedule() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = openEvent(50);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatus(EVENT_ID, RegistrationStatus.REGISTERED))
                .thenReturn(0L);
        when(registrationRepository.existsStudentScheduleConflict(
                STUDENT_ID, RegistrationStatus.REGISTERED,
                event.getStartTime(), event.getEndTime(), EVENT_ID))
                .thenReturn(true);

        assertThatThrownBy(() -> registrationService.register(EVENT_ID))
                .isInstanceOf(StudentScheduleConflictException.class);

        verify(registrationRepository, never()).save(any(Registration.class));
    }

    @Test
    void registerReusesCancelledRegistrationRow() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = openEvent(50);
        Registration cancelled = registration(event, student, RegistrationStatus.CANCELLED);
        cancelled.setId(555L);
        cancelled.setRegisteredAt(Instant.now().minusSeconds(86_400));
        cancelled.setCancelledAt(Instant.now().minusSeconds(3_600));

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findByIdForUpdate(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(cancelled));
        when(registrationRepository.countByEventIdAndStatus(EVENT_ID, RegistrationStatus.REGISTERED))
                .thenReturn(0L);
        when(registrationRepository.existsStudentScheduleConflict(
                STUDENT_ID, RegistrationStatus.REGISTERED,
                event.getStartTime(), event.getEndTime(), EVENT_ID))
                .thenReturn(false);
        when(registrationRepository.save(any(Registration.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(registrationMapper.toDto(any(Registration.class))).thenReturn(registrationDto());

        registrationService.register(EVENT_ID);

        ArgumentCaptor<Registration> captor = ArgumentCaptor.forClass(Registration.class);
        verify(registrationRepository).save(captor.capture());
        Registration saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(555L);
        assertThat(saved.getStatus()).isEqualTo(RegistrationStatus.REGISTERED);
        assertThat(saved.getCancelledAt()).isNull();
    }

    // ------------------------------------------------------------------ //
    //  Cancel                                                             //
    // ------------------------------------------------------------------ //

    @Test
    void cancelMarksRegistrationCancelledBeforeStart() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = openEvent(50);
        Registration registration = registration(event, student, RegistrationStatus.REGISTERED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration));
        when(registrationRepository.save(any(Registration.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(registrationMapper.toDto(any(Registration.class))).thenReturn(registrationDto());

        registrationService.cancel(EVENT_ID);

        assertThat(registration.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
        assertThat(registration.getCancelledAt()).isNotNull();
        verify(registrationRepository).save(registration);
    }

    @Test
    void cancelRejectsAfterStartTime() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = openEvent(50);
        event.setStartTime(Instant.now().minusSeconds(60));
        event.setEndTime(Instant.now().plusSeconds(3_600));
        event.setRegistrationDeadline(Instant.now().minusSeconds(600));
        Registration registration = registration(event, student, RegistrationStatus.REGISTERED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration));

        assertThatThrownBy(() -> registrationService.cancel(EVENT_ID))
                .isInstanceOf(RegistrationClosedException.class);

        assertThat(registration.getStatus()).isEqualTo(RegistrationStatus.REGISTERED);
        verify(registrationRepository, never()).save(any(Registration.class));
    }

    @Test
    void cancelRejectsStudentWithoutRegistration() {
        User student = user(STUDENT_ID, Role.STUDENT);
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(openEvent(50)));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> registrationService.cancel(EVENT_ID))
                .isInstanceOf(NotRegisteredException.class);
    }

    @Test
    void cancelRejectsNonStudent() {
        when(currentUserService.getCurrentUser()).thenReturn(user(1L, Role.SUPER_ADMIN));

        assertThatThrownBy(() -> registrationService.cancel(EVENT_ID))
                .isInstanceOf(ForbiddenException.class);

        verify(eventRepository, never()).findById(any());
    }

    // ------------------------------------------------------------------ //
    //  Lists                                                              //
    // ------------------------------------------------------------------ //

    @Test
    void myRegistrationsFiltersByStatus() {
        User student = user(STUDENT_ID, Role.STUDENT);
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(registrationRepository.findAllByUserIdAndStatus(
                eq(STUDENT_ID), eq(RegistrationStatus.CANCELLED), any()))
                .thenReturn(Page.empty());

        PageResponse<RegistrationDto> result = registrationService.myRegistrations(
                RegistrationStatus.CANCELLED, PageRequest.of(0, 10));

        assertThat(result.content()).isEmpty();
        verify(registrationRepository).findAllByUserIdAndStatus(
                eq(STUDENT_ID), eq(RegistrationStatus.CANCELLED), any());
    }

    @Test
    void myRegistrationsWithoutStatusReturnsAllOwnRegistrations() {
        User student = user(STUDENT_ID, Role.STUDENT);
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(registrationRepository.findAllByUserId(eq(STUDENT_ID), any()))
                .thenReturn(Page.empty());

        registrationService.myRegistrations(null, PageRequest.of(0, 10));

        verify(registrationRepository).findAllByUserId(eq(STUDENT_ID), any());
    }

    @Test
    void adminRegistrantListRequiresClubOwnership() {
        User clubAdmin = user(2L, Role.CLUB_ADMIN);
        Event event = openEvent(50);

        when(currentUserService.getCurrentUser()).thenReturn(clubAdmin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        doThrow(new ForbiddenException("not your club"))
                .when(clubAccessService).assertCanManage(clubAdmin, event.getClub().getId());

        assertThatThrownBy(() -> registrationService.listEventRegistrations(
                EVENT_ID, PageRequest.of(0, 10)))
                .isInstanceOf(ForbiddenException.class);

        verify(registrationRepository, never()).findAllByEventId(any(), any());
    }

    @Test
    void superAdminCanListEventRegistrations() {
        User superAdmin = user(1L, Role.SUPER_ADMIN);
        Event event = openEvent(50);

        when(currentUserService.getCurrentUser()).thenReturn(superAdmin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findAllByEventId(eq(EVENT_ID), any()))
                .thenReturn(Page.empty());

        PageResponse<RegistrationDto> result = registrationService.listEventRegistrations(
                EVENT_ID, PageRequest.of(0, 10));

        assertThat(result.content()).isEmpty();
        verify(clubAccessService).assertCanManage(
                superAdmin, event.getClub().getId());
    }

    // ------------------------------------------------------------------ //
    //  Helpers                                                            //
    // ------------------------------------------------------------------ //

    private User user(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setName("User " + id);
        user.setEmail("user" + id + "@example.com");
        user.setPasswordHash("hash");
        user.setRole(role);
        user.setRollNumber(role == Role.STUDENT ? "R" + id : null);
        user.setDepartment(role == Role.STUDENT ? "CSE" : null);
        user.setYearOfStudy(role == Role.STUDENT ? (byte) 2 : null);
        user.setActive(true);
        return user;
    }

    private Club club() {
        Club club = new Club();
        club.setId(10L);
        club.setName("Tech Club");
        club.setActive(true);
        return club;
    }

    private Event openEvent(int capacity) {
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = new Event();
        event.setId(EVENT_ID);
        event.setClub(club());
        event.setTitle("Test Event");
        event.setDescription("Description");
        event.setCategory(EventCategory.TECHNICAL);
        event.setStartTime(start);
        event.setEndTime(start.plusSeconds(3_600));
        event.setRegistrationDeadline(start.minusSeconds(600));
        event.setCapacity(capacity);
        event.setStatus(EventStatus.PUBLISHED);
        event.setCreatedAt(start.minusSeconds(86_400));
        event.setUpdatedAt(start.minusSeconds(86_400));
        return event;
    }

    private Registration registration(Event event, User user, RegistrationStatus status) {
        Registration registration = new Registration();
        registration.setId(500L);
        registration.setEvent(event);
        registration.setUser(user);
        registration.setStatus(status);
        registration.setRegisteredAt(Instant.now().minusSeconds(3_600));
        return registration;
    }

    private RegistrationDto registrationDto() {
        Instant start = Instant.now().plusSeconds(3_600);
        return new RegistrationDto(
                900L,
                new RegistrationDto.EventSummary(
                        EVENT_ID, "Test Event", start, start.plusSeconds(3_600),
                        EventStatus.PUBLISHED),
                new RegistrationDto.UserSummary(
                        STUDENT_ID, "Student", "R7", "CSE", 2),
                RegistrationStatus.REGISTERED,
                Instant.now()
        );
    }
}
