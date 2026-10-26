package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 400 — QR token is malformed or signature is invalid. */
public class QrInvalidException extends EventifyException {
    public QrInvalidException() {
        super(ErrorCode.QR_INVALID, HttpStatus.BAD_REQUEST, "QR token is invalid.");
    }
}
