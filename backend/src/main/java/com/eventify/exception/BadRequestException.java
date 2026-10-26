package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 400 — a business rule was violated (e.g. end_time before start_time). */
public class BadRequestException extends EventifyException {
    public BadRequestException(String message) {
        super(ErrorCode.BAD_REQUEST_RULE, HttpStatus.BAD_REQUEST, message);
    }
}
