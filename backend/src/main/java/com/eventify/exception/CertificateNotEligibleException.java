package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 403 — student has no attendance row, or the event is not COMPLETED. */
public class CertificateNotEligibleException extends EventifyException {
    public CertificateNotEligibleException(String message) {
        super(ErrorCode.CERTIFICATE_NOT_ELIGIBLE, HttpStatus.FORBIDDEN, message);
    }
}
