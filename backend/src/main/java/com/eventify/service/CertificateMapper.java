package com.eventify.service;

import com.eventify.dto.response.CertificateDto;
import com.eventify.entity.Certificate;
import org.springframework.stereotype.Component;

/**
 * Maps {@link Certificate} entities to {@link CertificateDto} responses (PRD §8.4).
 */
@Component
public class CertificateMapper {

    public CertificateDto toDto(Certificate certificate) {
        CertificateDto.UserSummary user = new CertificateDto.UserSummary(
                certificate.getUser().getId(),
                certificate.getUser().getName(),
                certificate.getUser().getRollNumber()
        );

        return new CertificateDto(
                certificate.getId(),
                certificate.getEvent().getId(),
                certificate.getEvent().getTitle(),
                certificate.getEvent().getClub().getName(),
                certificate.getCertificateCode(),
                certificate.getStatus(),
                certificate.getIssuedAt(),
                user
        );
    }
}
