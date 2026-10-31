package com.eventify.controller;

import com.eventify.dto.request.RevokeCertificateRequest;
import com.eventify.dto.response.CertificateDto;
import com.eventify.dto.response.CertificateGenerationResponse;
import com.eventify.dto.response.PageResponse;
import com.eventify.service.CertificateService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Certificate endpoints (PRD §8.3 — Certificates, rules §6.6).
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CertificateController {

    private final CertificateService certificateService;

    @PostMapping("/events/{id}/certificates/generate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public CertificateGenerationResponse generate(@PathVariable Long id) {
        return certificateService.generateForEvent(id);
    }

    @GetMapping("/events/{id}/certificates")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public PageResponse<CertificateDto> listEventCertificates(
            @PathVariable Long id,
            @PageableDefault(size = 10, sort = "issuedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return certificateService.listEventCertificates(id, pageable);
    }

    @GetMapping("/me/certificates")
    @PreAuthorize("hasRole('STUDENT')")
    public PageResponse<CertificateDto> myCertificates(
            @PageableDefault(size = 10, sort = "issuedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return certificateService.myCertificates(pageable);
    }

    @GetMapping("/certificates/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        CertificateService.CertificateDownload download = certificateService.download(id);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(download.filename())
                                .build()
                                .toString())
                .body(download.content());
    }

    @PostMapping("/certificates/{id}/revoke")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CLUB_ADMIN')")
    public CertificateDto revoke(@PathVariable Long id,
                                 @Valid @RequestBody RevokeCertificateRequest request) {
        return certificateService.revoke(id, request.reason());
    }
}
