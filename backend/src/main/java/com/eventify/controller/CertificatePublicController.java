package com.eventify.controller;

import com.eventify.dto.response.VerifyCertificateResponse;
import com.eventify.service.CertificateService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public certificate verification endpoint (PRD §8.3, §7.3).
 * {@code /api/public/**} is already permitted in SecurityConfig.
 */
@RestController
@RequestMapping("/api/public/certificates")
@RequiredArgsConstructor
public class CertificatePublicController {

    private final CertificateService certificateService;

    @GetMapping("/verify/{code}")
    public VerifyCertificateResponse verify(@PathVariable String code,
                                            @RequestParam(required = false) String sig) {
        return certificateService.verify(code, sig);
    }
}
