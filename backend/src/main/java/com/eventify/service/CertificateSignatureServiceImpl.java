package com.eventify.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Placeholder implementation of {@link CertificateSignatureService} (PRD §7.3).
 *
 * <p>This class intentionally does not implement HMAC and never reads
 * {@code CERT_HMAC_SECRET}. It exists only so the certificate flow can be wired
 * and tested before the developer supplies the real implementation.
 */
@Service
@Slf4j
public class CertificateSignatureServiceImpl implements CertificateSignatureService {

    @PostConstruct
    void warnPlaceholderActive() {
        log.warn("CertificateSignatureServiceImpl is a PLACEHOLDER — certificate signatures "
                + "are not cryptographically verified. Implement per PRD §7.3.");
    }

    @Override
    public String newCode() {
        // TODO(DEV): implement per PRD §7.3
        return UUID.randomUUID().toString();
    }

    @Override
    public String sign(String certificateCode) {
        // TODO(DEV): implement per PRD §7.3
        return "DEV";
    }

    @Override
    public boolean verify(String certificateCode, String signature) {
        // TODO(DEV): implement per PRD §7.3
        return true;
    }
}
