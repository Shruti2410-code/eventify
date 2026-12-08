package com.eventify.service;

import com.eventify.config.EventifyProperties;
import com.eventify.dto.response.AttendanceDto;
import com.eventify.dto.response.AttendanceQrResponse;
import com.eventify.dto.response.EventAttendanceResponse;
import com.eventify.dto.response.PageResponse;
import com.eventify.entity.Attendance;
import com.eventify.entity.AttendanceMethod;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Registration;
import com.eventify.entity.RegistrationStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.AttendanceWindowClosedException;
import com.eventify.exception.ForbiddenException;
import com.eventify.exception.InvalidEventStateException;
import com.eventify.exception.NotRegisteredException;
import com.eventify.repository.AttendanceRepository;
import com.eventify.repository.EventRepository;
import com.eventify.repository.RegistrationRepository;
import com.eventify.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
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
 * Pure Mockito unit tests for the attendance rules in PRD §6.5.
 * No Spring context, no database.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    private static final Long EVENT_ID = 100L;
    private static final Long STUDENT_ID = 7L;
    private static final Long ADMIN_ID = 2L;
    private static final String TEST_TOKEN = "v1:100:0:test-signature";

    @Mock
    private EventRepository eventRepository;
    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private AttendanceRepository attendanceRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ClubAccessService clubAccessService;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private AttendanceTokenService attendanceTokenService;

    private AttendanceService attendanceService;

    @BeforeEach
    void setUp() {
        EventifyProperties properties = new EventifyProperties();
        properties.getAttendance().setOpenBeforeMinutes(15);
        properties.getAttendance().setCloseAfterMinutes(30);
        properties.getAttendance().setQrRotationSeconds(30);

        attendanceService = new AttendanceService(
                eventRepository,
                registrationRepository,
                attendanceRepository,
                userRepository,
                clubAccessService,
                currentUserService,
                attendanceTokenService,
                new AttendanceMapper(),
                properties);
    }

    // ------------------------------------------------------------------ //
    //  QR                                                                 //
    // ------------------------------------------------------------------ //

    @Test
    void getCurrentQrReturnsTokenAndPngForPublishedEvent() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(attendanceTokenService.generate(eq(EVENT_ID), any(Instant.class)))
                .thenReturn(TEST_TOKEN);

        AttendanceQrResponse response = attendanceService.getCurrentQr(EVENT_ID);

        assertThat(response.eventId()).isEqualTo(EVENT_ID);
        assertThat(response.token()).isEqualTo(TEST_TOKEN);
        assertThat(response.refreshInSeconds()).isEqualTo(30);
        assertThat(response.expiresAt()).isAfter(Instant.now().minusSeconds(1));

        byte[] png = Base64.getDecoder().decode(response.qrImageBase64());
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(png[1]).isEqualTo((byte) 0x50);
        assertThat(png[2]).isEqualTo((byte) 0x4E);
        assertThat(png[3]).isEqualTo((byte) 0x47);
        verify(clubAccessService).assertCanManage(admin, event.getClub().getId());
    }

    @Test
    void getCurrentQrRejectsEventThatIsNotPublished() {
        User admin = user(ADMIN_ID, Role.SUPER_ADMIN);
        Event event = event(EventStatus.DRAFT);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> attendanceService.getCurrentQr(EVENT_ID))
                .isInstanceOf(InvalidEventStateException.class);

        verify(attendanceTokenService, never()).generate(any(), any());
    }

    @Test
    void getCurrentQrRejectsAdminOfAnotherClub() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        doThrow(new ForbiddenException("not your club"))
                .when(clubAccessService).assertCanManage(admin, event.getClub().getId());

        assertThatThrownBy(() -> attendanceService.getCurrentQr(EVENT_ID))
                .isInstanceOf(ForbiddenException.class);

        verify(attendanceTokenService, never()).generate(any(), any());
    }

    // ------------------------------------------------------------------ //
    //  Student marking                                                    //
    // ------------------------------------------------------------------ //

    @Test
    void markCreatesQrAttendanceForRegisteredStudentInsideWindow() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceTokenService.validate(eq(TEST_TOKEN), any(Instant.class)))
                .thenReturn(EVENT_ID);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration(event, student, RegistrationStatus.REGISTERED)));
        when(attendanceRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(invocation -> {
            Attendance saved = invocation.getArgument(0);
            saved.setId(900L);
            return saved;
        });

        AttendanceDto result = attendanceService.mark(TEST_TOKEN);

        assertThat(result.id()).isEqualTo(900L);
        assertThat(result.eventId()).isEqualTo(EVENT_ID);
        assertThat(result.method()).isEqualTo(AttendanceMethod.QR);

        ArgumentCaptor<Attendance> captor = ArgumentCaptor.forClass(Attendance.class);
        verify(attendanceRepository).save(captor.capture());
        Attendance saved = captor.getValue();
        assertThat(saved.getEvent()).isSameAs(event);
        assertThat(saved.getUser()).isSameAs(student);
        assertThat(saved.getMethod()).isEqualTo(AttendanceMethod.QR);
        assertThat(saved.getMarkedBy()).isNull();
        assertThat(saved.getMarkedAt()).isNotNull();
    }

    @Test
    void markRejectsUnregisteredStudent() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceTokenService.validate(eq(TEST_TOKEN), any(Instant.class)))
                .thenReturn(EVENT_ID);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendanceService.mark(TEST_TOKEN))
                .isInstanceOf(NotRegisteredException.class);

        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    @Test
    void markRejectsCancelledRegistration() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceTokenService.validate(eq(TEST_TOKEN), any(Instant.class)))
                .thenReturn(EVENT_ID);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration(event, student, RegistrationStatus.CANCELLED)));

        assertThatThrownBy(() -> attendanceService.mark(TEST_TOKEN))
                .isInstanceOf(NotRegisteredException.class);

        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    @Test
    void markRejectsBeforeAttendanceWindowOpens() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);
        event.setStartTime(Instant.now().plusSeconds(3_600));
        event.setEndTime(Instant.now().plusSeconds(7_200));

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceTokenService.validate(eq(TEST_TOKEN), any(Instant.class)))
                .thenReturn(EVENT_ID);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration(event, student, RegistrationStatus.REGISTERED)));

        assertThatThrownBy(() -> attendanceService.mark(TEST_TOKEN))
                .isInstanceOf(AttendanceWindowClosedException.class);

        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    @Test
    void markRejectsAfterAttendanceWindowCloses() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);
        event.setStartTime(Instant.now().minusSeconds(7_200));
        event.setEndTime(Instant.now().minusSeconds(1_860));

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceTokenService.validate(eq(TEST_TOKEN), any(Instant.class)))
                .thenReturn(EVENT_ID);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration(event, student, RegistrationStatus.REGISTERED)));

        assertThatThrownBy(() -> attendanceService.mark(TEST_TOKEN))
                .isInstanceOf(AttendanceWindowClosedException.class);

        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    @Test
    void markIsIdempotentAndReturnsExistingRow() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);
        Attendance existing = attendance(event, student, AttendanceMethod.QR, null);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceTokenService.validate(eq(TEST_TOKEN), any(Instant.class)))
                .thenReturn(EVENT_ID);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration(event, student, RegistrationStatus.REGISTERED)));
        when(attendanceRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(existing));

        AttendanceDto result = attendanceService.mark(TEST_TOKEN);

        assertThat(result.id()).isEqualTo(500L);
        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    @Test
    void markRejectsEventThatIsNotPublished() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.DRAFT);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceTokenService.validate(eq(TEST_TOKEN), any(Instant.class)))
                .thenReturn(EVENT_ID);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> attendanceService.mark(TEST_TOKEN))
                .isInstanceOf(InvalidEventStateException.class);

        verify(registrationRepository, never()).findByEventIdAndUserId(any(), any());
        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    // ------------------------------------------------------------------ //
    //  Manual marking                                                     //
    // ------------------------------------------------------------------ //

    @Test
    void manualMarkCreatesManualAttendanceWithMarkedBy() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration(event, student, RegistrationStatus.REGISTERED)));
        when(attendanceRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(invocation -> {
            Attendance saved = invocation.getArgument(0);
            saved.setId(901L);
            return saved;
        });

        AttendanceDto result = attendanceService.markManual(EVENT_ID, STUDENT_ID);

        assertThat(result.method()).isEqualTo(AttendanceMethod.MANUAL);
        ArgumentCaptor<Attendance> captor = ArgumentCaptor.forClass(Attendance.class);
        verify(attendanceRepository).save(captor.capture());
        Attendance saved = captor.getValue();
        assertThat(saved.getMethod()).isEqualTo(AttendanceMethod.MANUAL);
        assertThat(saved.getMarkedBy()).isSameAs(admin);
        assertThat(saved.getUser()).isSameAs(student);
        assertThat(saved.getMarkedAt()).isNotNull();
    }

    @Test
    void manualMarkAllowsCompletedEvent() {
        User admin = user(ADMIN_ID, Role.SUPER_ADMIN);
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.COMPLETED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(registration(event, student, RegistrationStatus.REGISTERED)));
        when(attendanceRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());
        when(attendanceRepository.save(any(Attendance.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AttendanceDto result = attendanceService.markManual(EVENT_ID, STUDENT_ID);

        assertThat(result.method()).isEqualTo(AttendanceMethod.MANUAL);
    }

    @Test
    void manualMarkRejectsDraftEvent() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.DRAFT);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> attendanceService.markManual(EVENT_ID, STUDENT_ID))
                .isInstanceOf(InvalidEventStateException.class);

        verify(userRepository, never()).findById(any());
        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    @Test
    void manualMarkRejectsUnregisteredStudent() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(registrationRepository.findByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendanceService.markManual(EVENT_ID, STUDENT_ID))
                .isInstanceOf(NotRegisteredException.class);

        verify(attendanceRepository, never()).save(any(Attendance.class));
    }

    // ------------------------------------------------------------------ //
    //  List and export                                                    //
    // ------------------------------------------------------------------ //

    @Test
    void listEventAttendanceReturnsSummaryAndPage() {
        User admin = user(ADMIN_ID, Role.SUPER_ADMIN);
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);
        Attendance attendance = attendance(event, student, AttendanceMethod.QR, null);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(registrationRepository.countByEventIdAndStatus(EVENT_ID, RegistrationStatus.REGISTERED))
                .thenReturn(5L);
        when(attendanceRepository.countByEventId(EVENT_ID)).thenReturn(3L);
        when(attendanceRepository.findAllByEventId(eq(EVENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(
                        List.of(attendance, attendance, attendance),
                        PageRequest.of(0, 10), 3));

        EventAttendanceResponse result = attendanceService.listEventAttendance(
                EVENT_ID, PageRequest.of(0, 10));

        assertThat(result.registeredCount()).isEqualTo(5L);
        assertThat(result.attendedCount()).isEqualTo(3L);
        assertThat(result.content()).hasSize(3);
        assertThat(result.totalElements()).isEqualTo(3L);
    }

    @Test
    void myAttendanceReturnsOnlyCurrentStudentsRows() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Event event = event(EventStatus.PUBLISHED);
        Attendance attendance = attendance(event, student, AttendanceMethod.MANUAL, null);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(attendanceRepository.findAllByUserId(eq(STUDENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(attendance), PageRequest.of(0, 10), 1));

        PageResponse<AttendanceDto> result =
                attendanceService.myAttendance(PageRequest.of(0, 10));

        assertThat(result.content()).hasSize(1);
        verify(attendanceRepository).findAllByUserId(eq(STUDENT_ID), any(Pageable.class));
    }

    @Test
    void exportCsvEscapesValuesAndFormulas() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.PUBLISHED);
        User student = user(STUDENT_ID, Role.STUDENT);
        student.setName("=SUM(A1:A2)");
        student.setRollNumber("R,7");
        student.setDepartment("CSE \"Quoted\"");
        Attendance attendance = attendance(event, student, AttendanceMethod.QR, null);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(attendanceRepository.findAllByEventIdOrderByMarkedAtAsc(EVENT_ID))
                .thenReturn(List.of(attendance));

        String csv = new String(attendanceService.exportCsv(EVENT_ID), StandardCharsets.UTF_8);

        assertThat(csv).startsWith("name,roll number,department,year,email,marked_at,method\r\n");
        assertThat(csv).contains("'=SUM(A1:A2)");
        assertThat(csv).contains("\"R,7\"");
        assertThat(csv).contains("\"CSE \"\"Quoted\"\"\"");
        assertThat(csv).contains(",QR\r\n");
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

    private Event event(EventStatus status) {
        Event event = new Event();
        event.setId(EVENT_ID);
        event.setClub(club());
        event.setTitle("Test Event");
        event.setCategory(EventCategory.TECHNICAL);
        event.setStartTime(Instant.now().minusSeconds(300));
        event.setEndTime(Instant.now().plusSeconds(3_600));
        event.setRegistrationDeadline(Instant.now().minusSeconds(3_600));
        event.setCapacity(50);
        event.setStatus(status);
        return event;
    }

    private Registration registration(Event event, User user, RegistrationStatus status) {
        Registration registration = new Registration();
        registration.setId(400L);
        registration.setEvent(event);
        registration.setUser(user);
        registration.setStatus(status);
        registration.setRegisteredAt(Instant.now().minusSeconds(3_600));
        return registration;
    }

    private Attendance attendance(Event event, User user, AttendanceMethod method, User markedBy) {
        Attendance attendance = new Attendance();
        attendance.setId(500L);
        attendance.setEvent(event);
        attendance.setUser(user);
        attendance.setMarkedAt(Instant.parse("2026-10-31T10:00:00Z"));
        attendance.setMethod(method);
        attendance.setMarkedBy(markedBy);
        return attendance;
    }
}
