package com.eventify.service;

import com.eventify.entity.Certificate;
import com.eventify.entity.CertificateStatus;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.entity.Venue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Smoke test for on-demand certificate PDF rendering with OpenPDF and a ZXing
 * verification QR (PRD §6.6).
 */
@ExtendWith(MockitoExtension.class)
class CertificatePdfServiceTest {

    @Mock
    private CertificateSignatureService certificateSignatureService;

    @Test
    void rendersA4LandscapePdfWithVerificationQr() {
        when(certificateSignatureService.sign("cert-code")).thenReturn("sig");

        CertificatePdfService pdfService = new CertificatePdfService(
                certificateSignatureService, "http://localhost:4200/");

        byte[] pdf = pdfService.render(certificate());

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
        assertThat(pdf.length).isGreaterThan(1_000);
    }

    private Certificate certificate() {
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

        User holder = new User();
        holder.setId(7L);
        holder.setName("Student One");
        holder.setEmail("student@example.com");
        holder.setPasswordHash("hash");
        holder.setRole(Role.STUDENT);
        holder.setRollNumber("R001");
        holder.setDepartment("CSE");
        holder.setYearOfStudy((byte) 2);
        holder.setActive(true);

        Event event = new Event();
        event.setId(100L);
        event.setClub(club);
        event.setVenue(venue);
        event.setTitle("Test Event");
        event.setCategory(EventCategory.TECHNICAL);
        event.setStartTime(Instant.parse("2026-10-20T10:00:00Z"));
        event.setEndTime(Instant.parse("2026-10-20T12:00:00Z"));
        event.setRegistrationDeadline(Instant.parse("2026-10-19T10:00:00Z"));
        event.setCapacity(50);
        event.setStatus(EventStatus.COMPLETED);

        Certificate certificate = new Certificate();
        certificate.setId(300L);
        certificate.setEvent(event);
        certificate.setUser(holder);
        certificate.setCertificateCode("cert-code");
        certificate.setStatus(CertificateStatus.ISSUED);
        certificate.setIssuedAt(Instant.parse("2026-10-21T09:00:00Z"));
        return certificate;
    }
}
