package com.eventify.service;

import com.eventify.dto.response.CertificateDto;
import com.eventify.dto.response.CertificateGenerationResponse;
import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.VerifyCertificateResponse;
import com.eventify.entity.Attendance;
import com.eventify.entity.AttendanceMethod;
import com.eventify.entity.Certificate;
import com.eventify.entity.CertificateStatus;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.entity.Venue;
import com.eventify.exception.CertificateNotEligibleException;
import com.eventify.exception.ForbiddenException;
import com.eventify.repository.AttendanceRepository;
import com.eventify.repository.CertificateRepository;
import com.eventify.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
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
 * Pure Mockito unit tests for the certificate rules in PRD §6.6 and the public
 * verification response in §8.4. No Spring context, no database.
 */
@ExtendWith(MockitoExtension.class)
class CertificateServiceTest {

    private static final Long EVENT_ID = 100L;
    private static final Long CERTIFICATE_ID = 300L;
    private static final Long STUDENT_ID = 7L;
    private static final Long OTHER_STUDENT_ID = 8L;
    private static final Long ADMIN_ID = 2L;
    private static final String TEST_CERT_SECRET =
            "test-only-cert-hmac-secret-0123456789abcdef";

    @Mock
    private EventRepository eventRepository;
    @Mock
    private AttendanceRepository attendanceRepository;
    @Mock
    private CertificateRepository certificateRepository;
    @Mock
    private ClubAccessService clubAccessService;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private CertificateSignatureService certificateSignatureService;
    @Mock
    private CertificatePdfService certificatePdfService;

    private CertificateService certificateService;

    @BeforeEach
    void setUp() {
        certificateService = serviceWith(certificateSignatureService);
    }

    private CertificateService serviceWith(CertificateSignatureService signatureService) {
        return new CertificateService(
                eventRepository,
                attendanceRepository,
                certificateRepository,
                clubAccessService,
                currentUserService,
                signatureService,
                new CertificateMapper(),
                certificatePdfService);
    }

    // ------------------------------------------------------------------ //
    //  Generation                                                         //
    // ------------------------------------------------------------------ //

    @Test
    void generateCreatesCertificatesOnlyForAttendees() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.COMPLETED);
        User attendeeOne = user(STUDENT_ID, Role.STUDENT);
        User attendeeTwo = user(OTHER_STUDENT_ID, Role.STUDENT);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(attendanceRepository.findAllByEventIdOrderByMarkedAtAsc(EVENT_ID)).thenReturn(List.of(
                attendance(event, attendeeOne),
                attendance(event, attendeeTwo)));
        when(certificateRepository.existsByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(false);
        when(certificateRepository.existsByEventIdAndUserId(EVENT_ID, OTHER_STUDENT_ID))
                .thenReturn(false);
        when(certificateSignatureService.newCode())
                .thenReturn("code-one", "code-two");
        when(certificateRepository.save(any(Certificate.class))).thenAnswer(invocation -> {
            Certificate saved = invocation.getArgument(0);
            saved.setId(CERTIFICATE_ID);
            return saved;
        });

        CertificateGenerationResponse result =
                certificateService.generateForEvent(EVENT_ID);

        assertThat(result.created()).isEqualTo(2);
        assertThat(result.alreadyExisted()).isZero();

        ArgumentCaptor<Certificate> captor = ArgumentCaptor.forClass(Certificate.class);
        verify(certificateRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        List<Certificate> saved = captor.getAllValues();
        assertThat(saved).extracting(Certificate::getCertificateCode)
                .containsExactly("code-one", "code-two");
        assertThat(saved).allSatisfy(certificate -> {
            assertThat(certificate.getStatus()).isEqualTo(CertificateStatus.ISSUED);
            assertThat(certificate.getIssuedAt()).isNotNull();
            assertThat(certificate.getEvent()).isSameAs(event);
        });
        assertThat(saved).extracting(certificate -> certificate.getUser().getId())
                .containsExactly(STUDENT_ID, OTHER_STUDENT_ID);
    }

    @Test
    void generateIsIdempotentForExistingCertificates() {
        User admin = user(ADMIN_ID, Role.SUPER_ADMIN);
        Event event = event(EventStatus.COMPLETED);
        User attendee = user(STUDENT_ID, Role.STUDENT);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(attendanceRepository.findAllByEventIdOrderByMarkedAtAsc(EVENT_ID))
                .thenReturn(List.of(attendance(event, attendee)));
        when(certificateRepository.existsByEventIdAndUserId(EVENT_ID, STUDENT_ID))
                .thenReturn(true);

        CertificateGenerationResponse result =
                certificateService.generateForEvent(EVENT_ID);

        assertThat(result.created()).isZero();
        assertThat(result.alreadyExisted()).isEqualTo(1);
        verify(certificateRepository, never()).save(any(Certificate.class));
        verify(certificateSignatureService, never()).newCode();
    }

    @Test
    void generateRejectsEventThatIsNotCompleted() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.PUBLISHED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> certificateService.generateForEvent(EVENT_ID))
                .isInstanceOf(CertificateNotEligibleException.class);

        verify(attendanceRepository, never())
                .findAllByEventIdOrderByMarkedAtAsc(any());
        verify(certificateRepository, never()).save(any(Certificate.class));
    }

    @Test
    void generateRequiresClubOwnership() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.COMPLETED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        doThrow(new ForbiddenException("not your club"))
                .when(clubAccessService).assertCanManage(admin, event.getClub().getId());

        assertThatThrownBy(() -> certificateService.generateForEvent(EVENT_ID))
                .isInstanceOf(ForbiddenException.class);

        verify(attendanceRepository, never())
                .findAllByEventIdOrderByMarkedAtAsc(any());
    }

    // ------------------------------------------------------------------ //
    //  Listing and revoke                                                 //
    // ------------------------------------------------------------------ //

    @Test
    void listEventCertificatesReturnsPage() {
        User admin = user(ADMIN_ID, Role.SUPER_ADMIN);
        Event event = event(EventStatus.COMPLETED);
        Certificate certificate = certificate(event, user(STUDENT_ID, Role.STUDENT),
                CertificateStatus.ISSUED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(EVENT_ID)).thenReturn(Optional.of(event));
        when(certificateRepository.findAllByEventId(eq(EVENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(certificate), PageRequest.of(0, 10), 1));

        PageResponse<CertificateDto> result =
                certificateService.listEventCertificates(EVENT_ID, PageRequest.of(0, 10));

        assertThat(result.content()).hasSize(1);
        assertThat(result.content().getFirst().certificateCode()).isEqualTo("cert-code");
    }

    @Test
    void revokeSetsStatusReasonAndTime() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Event event = event(EventStatus.COMPLETED);
        Certificate certificate = certificate(event, user(STUDENT_ID, Role.STUDENT),
                CertificateStatus.ISSUED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(certificateRepository.findById(CERTIFICATE_ID)).thenReturn(Optional.of(certificate));
        when(certificateRepository.save(any(Certificate.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CertificateDto result = certificateService.revoke(
                CERTIFICATE_ID, "  Issued in error  ");

        assertThat(result.status()).isEqualTo(CertificateStatus.REVOKED);
        assertThat(certificate.getRevokedReason()).isEqualTo("Issued in error");
        assertThat(certificate.getRevokedAt()).isNotNull();
        verify(clubAccessService).assertCanManage(admin, event.getClub().getId());
    }

    // ------------------------------------------------------------------ //
    //  Download permissions                                               //
    // ------------------------------------------------------------------ //

    @Test
    void ownerCanDownloadIssuedCertificate() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Certificate certificate = certificate(event(EventStatus.COMPLETED), student,
                CertificateStatus.ISSUED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(certificateRepository.findById(CERTIFICATE_ID)).thenReturn(Optional.of(certificate));
        when(certificatePdfService.render(certificate)).thenReturn(new byte[]{1, 2, 3});

        CertificateService.CertificateDownload download =
                certificateService.download(CERTIFICATE_ID);

        assertThat(download.content()).containsExactly(1, 2, 3);
        assertThat(download.filename()).isEqualTo("certificate-cert-code.pdf");
        verify(certificatePdfService).render(certificate);
    }

    @Test
    void studentCannotDownloadRevokedCertificate() {
        User student = user(STUDENT_ID, Role.STUDENT);
        Certificate certificate = certificate(event(EventStatus.COMPLETED), student,
                CertificateStatus.REVOKED);

        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(certificateRepository.findById(CERTIFICATE_ID)).thenReturn(Optional.of(certificate));

        assertThatThrownBy(() -> certificateService.download(CERTIFICATE_ID))
                .isInstanceOf(ForbiddenException.class);

        verify(certificatePdfService, never()).render(any());
    }

    @Test
    void studentCannotDownloadSomeoneElsesCertificate() {
        User otherStudent = user(OTHER_STUDENT_ID, Role.STUDENT);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.ISSUED);

        when(currentUserService.getCurrentUser()).thenReturn(otherStudent);
        when(certificateRepository.findById(CERTIFICATE_ID)).thenReturn(Optional.of(certificate));

        assertThatThrownBy(() -> certificateService.download(CERTIFICATE_ID))
                .isInstanceOf(ForbiddenException.class);

        verify(certificatePdfService, never()).render(any());
    }

    @Test
    void clubAdminCanDownloadAnyCertificateForOwnClub() {
        User admin = user(ADMIN_ID, Role.CLUB_ADMIN);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.REVOKED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(certificateRepository.findById(CERTIFICATE_ID)).thenReturn(Optional.of(certificate));
        when(clubAccessService.isAdminOfClub(admin, certificate.getEvent().getClub().getId()))
                .thenReturn(true);
        when(certificatePdfService.render(certificate)).thenReturn(new byte[]{9});

        CertificateService.CertificateDownload download =
                certificateService.download(CERTIFICATE_ID);

        assertThat(download.content()).containsExactly(9);
    }

    @Test
    void superAdminCanDownloadAnyCertificate() {
        User admin = user(ADMIN_ID, Role.SUPER_ADMIN);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.ISSUED);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(certificateRepository.findById(CERTIFICATE_ID)).thenReturn(Optional.of(certificate));
        when(clubAccessService.isAdminOfClub(admin, certificate.getEvent().getClub().getId()))
                .thenReturn(true);
        when(certificatePdfService.render(certificate)).thenReturn(new byte[]{4});

        assertThat(certificateService.download(CERTIFICATE_ID).content())
                .containsExactly(4);
    }

    // ------------------------------------------------------------------ //
    //  Public verification                                                //
    // ------------------------------------------------------------------ //

    @Test
    void verifyReturnsIssuedCertificateForValidSignature() {
        Event event = event(EventStatus.COMPLETED);
        Certificate certificate = certificate(event, user(STUDENT_ID, Role.STUDENT),
                CertificateStatus.ISSUED);

        when(certificateSignatureService.verify(certificate, "sig")).thenReturn(true);
        when(certificateRepository.findByCertificateCode("cert-code"))
                .thenReturn(Optional.of(certificate));

        VerifyCertificateResponse result =
                certificateService.verify("cert-code", "sig");

        assertThat(result.valid()).isTrue();
        assertThat(result.status()).isEqualTo(CertificateStatus.ISSUED);
        assertThat(result.holderName()).isEqualTo("User 7");
        assertThat(result.eventTitle()).isEqualTo("Test Event");
        assertThat(result.clubName()).isEqualTo("Tech Club");
        assertThat(result.eventDate()).isEqualTo(event.getStartTime());
        assertThat(result.issuedAt()).isEqualTo(certificate.getIssuedAt());
    }

    @Test
    void verifyReturnsRevokedStatusForKnownCode() {
        Event event = event(EventStatus.COMPLETED);
        Certificate certificate = certificate(event, user(STUDENT_ID, Role.STUDENT),
                CertificateStatus.REVOKED);

        when(certificateSignatureService.verify(certificate, "sig")).thenReturn(true);
        when(certificateRepository.findByCertificateCode("cert-code"))
                .thenReturn(Optional.of(certificate));

        VerifyCertificateResponse result =
                certificateService.verify("cert-code", "sig");

        // The signature is cryptographically valid, but the certificate is not
        // active: status separates revocation from signature validity.
        assertThat(result.valid()).isTrue();
        assertThat(result.status()).isEqualTo(CertificateStatus.REVOKED);
        assertThat(result.holderName()).isEqualTo("User 7");
    }

    @Test
    void verifyReturnsInvalidForUnknownCode() {
        when(certificateRepository.findByCertificateCode("missing"))
                .thenReturn(Optional.empty());

        VerifyCertificateResponse result =
                certificateService.verify("missing", "sig");

        assertThat(result.valid()).isFalse();
        assertThat(result.status()).isNull();
        assertThat(result.holderName()).isNull();
        assertThat(result.eventTitle()).isNull();
        assertThat(result.clubName()).isNull();
        assertThat(result.eventDate()).isNull();
        assertThat(result.issuedAt()).isNull();
        verify(certificateSignatureService, never()).verify(any(), any());
    }

    @Test
    void verifyReturnsInvalidForBadSignature() {
        Event event = event(EventStatus.COMPLETED);
        Certificate certificate = certificate(event, user(STUDENT_ID, Role.STUDENT),
                CertificateStatus.ISSUED);

        when(certificateRepository.findByCertificateCode("cert-code"))
                .thenReturn(Optional.of(certificate));
        when(certificateSignatureService.verify(certificate, "bad")).thenReturn(false);

        VerifyCertificateResponse result =
                certificateService.verify("cert-code", "bad");

        assertThat(result.valid()).isFalse();
        assertThat(result.status()).isNull();
        assertThat(result.holderName()).isNull();
        verify(certificateRepository).findByCertificateCode("cert-code");
        verify(certificateSignatureService).verify(certificate, "bad");
    }

    @Test
    void verifyReturnsInvalidForMissingSignature() {
        VerifyCertificateResponse result =
                certificateService.verify("cert-code", null);

        assertThat(result.valid()).isFalse();
        assertThat(result.holderName()).isNull();
        verify(certificateSignatureService, never()).verify(any(), any());
        verify(certificateRepository, never()).findByCertificateCode(any());
    }

    // ------------------------------------------------------------------ //
    //  Public verification end-to-end with the real HMAC signer          //
    // ------------------------------------------------------------------ //

    @Test
    void verifyEndToEndAcceptsRealSignatureForIssuedCertificate() {
        CertificateSignatureServiceImpl signatureService =
                new CertificateSignatureServiceImpl(TEST_CERT_SECRET);
        CertificateService service = serviceWith(signatureService);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.ISSUED);

        when(certificateRepository.findByCertificateCode("cert-code"))
                .thenReturn(Optional.of(certificate));

        VerifyCertificateResponse result = service.verify(
                "cert-code", signatureService.sign(certificate));

        assertThat(result.valid()).isTrue();
        assertThat(result.status()).isEqualTo(CertificateStatus.ISSUED);
        assertThat(result.holderName()).isEqualTo("User 7");
        assertThat(result.eventTitle()).isEqualTo("Test Event");
    }

    @Test
    void verifyEndToEndRejectsSignatureAfterCertificateCodeChange() {
        CertificateSignatureServiceImpl signatureService =
                new CertificateSignatureServiceImpl(TEST_CERT_SECRET);
        CertificateService service = serviceWith(signatureService);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.ISSUED);
        String signature = signatureService.sign(certificate);

        certificate.setCertificateCode("changed-code");
        when(certificateRepository.findByCertificateCode("changed-code"))
                .thenReturn(Optional.of(certificate));

        VerifyCertificateResponse result = service.verify("changed-code", signature);

        assertThat(result.valid()).isFalse();
        assertThat(result.status()).isNull();
    }

    @Test
    void verifyEndToEndRejectsSignatureAfterStudentChange() {
        CertificateSignatureServiceImpl signatureService =
                new CertificateSignatureServiceImpl(TEST_CERT_SECRET);
        CertificateService service = serviceWith(signatureService);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.ISSUED);
        String signature = signatureService.sign(certificate);

        certificate.getUser().setId(OTHER_STUDENT_ID);
        when(certificateRepository.findByCertificateCode("cert-code"))
                .thenReturn(Optional.of(certificate));

        VerifyCertificateResponse result = service.verify("cert-code", signature);

        assertThat(result.valid()).isFalse();
        assertThat(result.holderName()).isNull();
    }

    @Test
    void verifyEndToEndRejectsSignatureAfterEventChange() {
        CertificateSignatureServiceImpl signatureService =
                new CertificateSignatureServiceImpl(TEST_CERT_SECRET);
        CertificateService service = serviceWith(signatureService);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.ISSUED);
        String signature = signatureService.sign(certificate);

        certificate.getEvent().setId(101L);
        when(certificateRepository.findByCertificateCode("cert-code"))
                .thenReturn(Optional.of(certificate));

        VerifyCertificateResponse result = service.verify("cert-code", signature);

        assertThat(result.valid()).isFalse();
        assertThat(result.eventTitle()).isNull();
    }

    @Test
    void verifyEndToEndReportsRevokedStatusForValidRealSignature() {
        CertificateSignatureServiceImpl signatureService =
                new CertificateSignatureServiceImpl(TEST_CERT_SECRET);
        CertificateService service = serviceWith(signatureService);
        Certificate certificate = certificate(event(EventStatus.COMPLETED),
                user(STUDENT_ID, Role.STUDENT), CertificateStatus.REVOKED);

        when(certificateRepository.findByCertificateCode("cert-code"))
                .thenReturn(Optional.of(certificate));

        VerifyCertificateResponse result = service.verify(
                "cert-code", signatureService.sign(certificate));

        assertThat(result.valid()).isTrue();
        assertThat(result.status()).isEqualTo(CertificateStatus.REVOKED);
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

    private Event event(EventStatus status) {
        Club club = new Club();
        club.setId(10L);
        club.setName("Tech Club");
        club.setActive(true);

        Venue venue = new Venue();
        venue.setId(20L);
        venue.setName("Main Auditorium");
        venue.setBuilding("Admin Block");
        venue.setCapacity(250);
        venue.setActive(true);

        Event event = new Event();
        event.setId(EVENT_ID);
        event.setClub(club);
        event.setVenue(venue);
        event.setTitle("Test Event");
        event.setCategory(EventCategory.TECHNICAL);
        event.setStartTime(Instant.parse("2026-10-20T10:00:00Z"));
        event.setEndTime(Instant.parse("2026-10-20T12:00:00Z"));
        event.setRegistrationDeadline(Instant.parse("2026-10-19T10:00:00Z"));
        event.setCapacity(50);
        event.setStatus(status);
        return event;
    }

    private Attendance attendance(Event event, User user) {
        Attendance attendance = new Attendance();
        attendance.setId(400L);
        attendance.setEvent(event);
        attendance.setUser(user);
        attendance.setMarkedAt(Instant.parse("2026-10-20T10:05:00Z"));
        attendance.setMethod(AttendanceMethod.QR);
        return attendance;
    }

    private Certificate certificate(Event event, User user, CertificateStatus status) {
        Certificate certificate = new Certificate();
        certificate.setId(CERTIFICATE_ID);
        certificate.setEvent(event);
        certificate.setUser(user);
        certificate.setCertificateCode("cert-code");
        certificate.setStatus(status);
        certificate.setIssuedAt(Instant.parse("2026-10-21T09:00:00Z"));
        return certificate;
    }
}
