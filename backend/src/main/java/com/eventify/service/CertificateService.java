package com.eventify.service;

import com.eventify.dto.response.CertificateDto;
import com.eventify.dto.response.CertificateGenerationResponse;
import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.VerifyCertificateResponse;
import com.eventify.entity.Attendance;
import com.eventify.entity.Certificate;
import com.eventify.entity.CertificateStatus;
import com.eventify.entity.Event;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.CertificateNotEligibleException;
import com.eventify.exception.ForbiddenException;
import com.eventify.exception.NotFoundException;
import com.eventify.repository.AttendanceRepository;
import com.eventify.repository.CertificateRepository;
import com.eventify.repository.EventRepository;
import com.eventify.util.PageableUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Certificate generation, listing, download, revoke and public verification
 * (PRD §6.6, §7.3, §8.3).
 */
@Service
@RequiredArgsConstructor
public class CertificateService {

    private static final Set<String> ALLOWED_SORT_PROPERTIES =
            Set.of("id", "issuedAt", "status");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "issuedAt");

    private final EventRepository eventRepository;
    private final AttendanceRepository attendanceRepository;
    private final CertificateRepository certificateRepository;
    private final ClubAccessService clubAccessService;
    private final CurrentUserService currentUserService;
    private final CertificateSignatureService certificateSignatureService;
    private final CertificateMapper certificateMapper;
    private final CertificatePdfService certificatePdfService;

    // ------------------------------------------------------------------ //
    //  Generation and listing                                             //
    // ------------------------------------------------------------------ //

    @Transactional
    public CertificateGenerationResponse generateForEvent(Long eventId) {
        User currentUser = currentUserService.getCurrentUser();
        requireAdmin(currentUser);

        Event event = findEvent(eventId);
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        if (event.getStatus() != EventStatus.COMPLETED) {
            throw new CertificateNotEligibleException(
                    "Certificates can be generated only for COMPLETED events");
        }

        Instant now = Instant.now();
        int created = 0;
        int alreadyExisted = 0;

        List<Attendance> attendees =
                attendanceRepository.findAllByEventIdOrderByMarkedAtAsc(eventId);
        for (Attendance attendance : attendees) {
            Long userId = attendance.getUser().getId();
            if (certificateRepository.existsByEventIdAndUserId(eventId, userId)) {
                alreadyExisted++;
                continue;
            }

            Certificate certificate = new Certificate();
            certificate.setEvent(event);
            certificate.setUser(attendance.getUser());
            certificate.setCertificateCode(certificateSignatureService.newCode());
            certificate.setStatus(CertificateStatus.ISSUED);
            certificate.setIssuedAt(now);
            certificateRepository.save(certificate);
            created++;
        }

        return new CertificateGenerationResponse(created, alreadyExisted);
    }

    @Transactional(readOnly = true)
    public PageResponse<CertificateDto> listEventCertificates(Long eventId, Pageable pageable) {
        User currentUser = currentUserService.getCurrentUser();
        requireAdmin(currentUser);

        Event event = findEvent(eventId);
        clubAccessService.assertCanManage(currentUser, event.getClub().getId());

        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, DEFAULT_SORT);

        Page<CertificateDto> page = certificateRepository
                .findAllByEventId(eventId, effectivePageable)
                .map(certificateMapper::toDto);

        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PageResponse<CertificateDto> myCertificates(Pageable pageable) {
        User student = requireStudent();
        Pageable effectivePageable = PageableUtils.sanitize(
                pageable, ALLOWED_SORT_PROPERTIES, DEFAULT_SORT);

        Page<CertificateDto> page = certificateRepository
                .findAllByUserId(student.getId(), effectivePageable)
                .map(certificateMapper::toDto);

        return PageResponse.from(page);
    }

    // ------------------------------------------------------------------ //
    //  Revoke and download                                                //
    // ------------------------------------------------------------------ //

    @Transactional
    public CertificateDto revoke(Long certificateId, String reason) {
        User currentUser = currentUserService.getCurrentUser();
        requireAdmin(currentUser);

        Certificate certificate = findCertificate(certificateId);
        clubAccessService.assertCanManage(
                currentUser, certificate.getEvent().getClub().getId());

        certificate.setStatus(CertificateStatus.REVOKED);
        certificate.setRevokedAt(Instant.now());
        certificate.setRevokedReason(reason == null ? null : reason.trim());

        return certificateMapper.toDto(certificateRepository.save(certificate));
    }

    @Transactional(readOnly = true)
    public CertificateDownload download(Long certificateId) {
        User currentUser = currentUserService.getCurrentUser();
        Certificate certificate = findCertificate(certificateId);

        boolean clubAdmin = clubAccessService.isAdminOfClub(
                currentUser, certificate.getEvent().getClub().getId());
        boolean owner = certificate.getUser().getId().equals(currentUser.getId());

        if (!clubAdmin && !owner) {
            throw new ForbiddenException("You can download only your own certificates");
        }
        if (!clubAdmin && certificate.getStatus() == CertificateStatus.REVOKED) {
            throw new ForbiddenException("Revoked certificates cannot be downloaded");
        }

        byte[] pdf = certificatePdfService.render(certificate);
        String filename = "certificate-" + certificate.getCertificateCode() + ".pdf";
        return new CertificateDownload(pdf, filename);
    }

    // ------------------------------------------------------------------ //
    //  Public verification                                                //
    // ------------------------------------------------------------------ //

    @Transactional(readOnly = true)
    public VerifyCertificateResponse verify(String certificateCode, String signature) {
        if (!StringUtils.hasText(certificateCode) || !StringUtils.hasText(signature)) {
            return invalidVerification();
        }

        // Existence check first: the canonical signature covers stored identity
        // data (event/user ids and issuedAt), not just the public code.
        Optional<Certificate> found = certificateRepository.findByCertificateCode(certificateCode);
        if (found.isEmpty()) {
            return invalidVerification();
        }

        // Cryptographic validity is checked separately from the database status.
        // An unknown code and a bad signature produce the same response so the
        // public endpoint does not reveal which check failed.
        Certificate certificate = found.get();
        if (!certificateSignatureService.verify(certificate, signature)) {
            return invalidVerification();
        }

        // A valid signature on a REVOKED row is still reported with status
        // REVOKED; revocation never turns the certificate back into an active one.
        return new VerifyCertificateResponse(
                true,
                certificate.getStatus(),
                certificate.getUser().getName(),
                certificate.getEvent().getTitle(),
                certificate.getEvent().getClub().getName(),
                certificate.getEvent().getStartTime(),
                certificate.getIssuedAt());
    }

    // ------------------------------------------------------------------ //
    //  Helpers                                                            //
    // ------------------------------------------------------------------ //

    private static VerifyCertificateResponse invalidVerification() {
        return new VerifyCertificateResponse(
                false, null, null, null, null, null, null);
    }

    private User requireStudent() {
        User currentUser = currentUserService.getCurrentUser();
        if (currentUser.getRole() != Role.STUDENT) {
            throw new ForbiddenException("Only students can view their own certificates");
        }
        return currentUser;
    }

    private void requireAdmin(User user) {
        if (user.getRole() != Role.SUPER_ADMIN && user.getRole() != Role.CLUB_ADMIN) {
            throw new ForbiddenException(
                    "Only club admins and super admins can manage certificates");
        }
    }

    private Event findEvent(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Event not found: " + id));
    }

    private Certificate findCertificate(Long id) {
        return certificateRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Certificate not found: " + id));
    }

    /**
     * PDF bytes plus the download filename.
     */
    public record CertificateDownload(byte[] content, String filename) {
    }
}
