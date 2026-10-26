package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 400 — QR token's time window has expired. */
public class QrExpiredException extends EventifyException {
    public QrExpiredException() {
        super(ErrorCode.QR_EXPIRED, HttpStatus.BAD_REQUEST, "QR token has expired.");
    }
}
