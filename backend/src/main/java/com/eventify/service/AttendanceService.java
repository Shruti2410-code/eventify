package com.eventify.service;

import com.eventify.config.EventifyProperties;
import com.eventify.dto.response.AttendanceDto;
import com.eventify.dto.response.AttendanceQrResponse;
import com.eventify.dto.response.EventAttendanceResponse;
import com.eventify.dto.response.PageResponse;
import com.eventify.entity.Attendance;
import com.eventify.entity.AttendanceMethod;
import com.eventify.entity.Event;
import com.eventify.entity.EventStatus;
import com.eventify.entity.RegistrationStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.AttendanceWindowClosedException;
import com.eventify.exception.ForbiddenException;
import com.eventify.exception.InvalidEventStateException;
import com.eventify.exception.NotFoundException;
import com.eventify.exception.NotRegisteredException;
import com.eventify.repository.AttendanceRepository;
import com.eventify.repository.EventRepository;
import com.eventify.repository.RegistrationRepository;
import com.eventify.repository.UserRepository;
import com.eventify.util.CsvUtils;
import com.eventify.util.PageableUtils;
import com.eventify.util.QrCodeGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Attendance QR, marking, listing and CSV export (PRD §6.5, §7.2, §8.3).
 */
@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of("id", "markedAt");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "markedAt");

    private static final String CSV_HEADER =
            "name,roll number,department,year,email,marked_at,method\r\n";

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final ClubAccessService clubAccessService;
    private final CurrentUserService currentUserService;
    private final AttendanceTokenService attendanceTokenService;
    private final AttendanceMapper attendanceMapper;
    private final EventifyProperties properties;

    // ------------------------------------------------------------------ //
    //  QR                                                                 //
    // ------------------------------------------------------------------ //

    @Transactional(readOnly = true)
    public AttendanceQrResponse getCurrentQr(Long eventId) {
        User currentUser = currentUserService.getCurrentUser();
        requireAdmin(currentUser);

        Event event = findEvent(eventId);
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new InvalidEventStateException(
                    "Attendance QR is available only for PUBLISHED events");
        }

        Instant now = Instant.now();
        String token = attendanceTokenService.generate(eventId, now);
        int rotationSeconds = Math.max(1, properties.getAttendance().getQrRotationSeconds());
        Instant expiresAt = Instant.ofEpochSecond(
                (now.getEpochSecond() / rotationSeconds + 1) * rotationSeconds);

        return new AttendanceQrResponse(
                eventId,
                token,
                QrCodeGenerator.pngBase64(token),
                expiresAt,
                rotationSeconds
        );
    }

    // ------------------------------------------------------------------ //
    //  Marking                                                            //
    // ------------------------------------------------------------------ //

    @Transactional
    public AttendanceDto mark(String token) {
        User student = requireStudent();
        Instant now = Instant.now();

        Long eventId = attendanceTokenService.validate(token, now);
        Event event = findEvent(eventId);

        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new InvalidEventStateException(
                    "Attendance can be marked only for PUBLISHED events");
        }

        assertRegistered(eventId, student.getId());
        assertWithinWindow(event, now);

        Optional<Attendance> existing =
                attendanceRepository.findByEventIdAndUserId(eventId, student.getId());
        if (existing.isPresent()) {
            return attendanceMapper.toDto(existing.get());
        }

        Attendance attendance = new Attendance();
        attendance.setEvent(event);
        attendance.setUser(student);
        attendance.setMarkedAt(now);
        attendance.setMethod(AttendanceMethod.QR);

        return attendanceMapper.toDto(attendanceRepository.save(attendance));
    }

    @Transactional
    public AttendanceDto markManual(Long eventId, Long userId) {
        User currentUser = currentUserService.getCurrentUser();
        requireAdmin(currentUser);

        Event event = findEvent(eventId);
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() != EventStatus.PUBLISHED
                && event.getStatus() != EventStatus.COMPLETED) {
            throw new InvalidEventStateException(
                    "Manual attendance is allowed only for PUBLISHED or COMPLETED events");
        }

        User student = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));

        assertRegistered(eventId, student.getId());

        Optional<Attendance> existing =
                attendanceRepository.findByEventIdAndUserId(eventId, student.getId());
        if (existing.isPresent()) {
            return attendanceMapper.toDto(existing.get());
        }

        Attendance attendance = new Attendance();
        attendance.setEvent(event);
        attendance.setUser(student);
        attendance.setMarkedAt(Instant.now());
        attendance.setMethod(AttendanceMethod.MANUAL);
        attendance.setMarkedBy(currentUser);

        return attendanceMapper.toDto(attendanceRepository.save(attendance));
    }

    // ------------------------------------------------------------------ //
    //  Lists and export                                                   //
    // ------------------------------------------------------------------ //

    @Transactional(readOnly = true)
    public EventAttendanceResponse listEventAttendance(Long eventId, Pageable pageable) {
        User currentUser = currentUserService.getCurrentUser();
        requireAdmin(currentUser);

        Event event = findEvent(eventId);
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, DEFAULT_SORT);

        long registeredCount = registrationRepository.countByEventIdAndStatus(
                eventId, RegistrationStatus.REGISTERED);
        long attendedCount = attendanceRepository.countByEventId(eventId);

        Page<AttendanceDto> page = attendanceRepository
                .findAllByEventId(eventId, effectivePageable)
                .map(attendanceMapper::toDto);

        return EventAttendanceResponse.from(
                registeredCount, attendedCount, PageResponse.from(page));
    }

    @Transactional(readOnly = true)
    public PageResponse<AttendanceDto> myAttendance(Pageable pageable) {
        User student = requireStudent();
        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, DEFAULT_SORT);

        Page<AttendanceDto> page = attendanceRepository
                .findAllByUserId(student.getId(), effectivePageable)
                .map(attendanceMapper::toDto);

        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(Long eventId) {
        User currentUser = currentUserService.getCurrentUser();
        requireAdmin(currentUser);

        Event event = findEvent(eventId);
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        List<Attendance> attendanceRows =
                attendanceRepository.findAllByEventIdOrderByMarkedAtAsc(eventId);

        StringBuilder csv = new StringBuilder(CSV_HEADER);
        for (Attendance attendance : attendanceRows) {
            User user = attendance.getUser();
            csv.append(CsvUtils.escape(user.getName())).append(',')
                    .append(CsvUtils.escape(user.getRollNumber())).append(',')
                    .append(CsvUtils.escape(user.getDepartment())).append(',')
                    .append(CsvUtils.escape(user.getYearOfStudy() == null
                            ? null
                            : user.getYearOfStudy().toString())).append(',')
                    .append(CsvUtils.escape(user.getEmail())).append(',')
                    .append(CsvUtils.escape(attendance.getMarkedAt() == null
                            ? null
                            : attendance.getMarkedAt().toString())).append(',')
                    .append(CsvUtils.escape(attendance.getMethod() == null
                            ? null
                            : attendance.getMethod().name()))
                    .append("\r\n");
        }

        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ //
    //  Helpers                                                            //
    // ------------------------------------------------------------------ //

    private void assertRegistered(Long eventId, Long userId) {
        registrationRepository.findByEventIdAndUserId(eventId, userId)
                .filter(registration -> registration.getStatus() == RegistrationStatus.REGISTERED)
                .orElseThrow(NotRegisteredException::new);
    }

    private void assertWithinWindow(Event event, Instant now) {
        Instant opensAt = event.getStartTime()
                .minus(Duration.ofMinutes(properties.getAttendance().getOpenBeforeMinutes()));
        Instant closesAt = event.getEndTime()
                .plus(Duration.ofMinutes(properties.getAttendance().getCloseAfterMinutes()));

        if (now.isBefore(opensAt) || now.isAfter(closesAt)) {
            throw new AttendanceWindowClosedException();
        }
    }

    private User requireStudent() {
        User currentUser = currentUserService.getCurrentUser();
        if (currentUser.getRole() != Role.STUDENT) {
            throw new ForbiddenException("Only students can mark their own attendance");
        }
        return currentUser;
    }

    private void requireAdmin(User user) {
        if (user.getRole() != Role.SUPER_ADMIN && user.getRole() != Role.CLUB_ADMIN) {
            throw new ForbiddenException(
                    "Only club admins and super admins can manage attendance");
        }
    }

    private Event findEvent(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Event not found: " + id));
    }
}
