package com.eventify.exception;

import org.springframework.http.HttpStatus;

/** 403 — role or club-ownership check failed. */
public class ForbiddenException extends EventifyException {
    public ForbiddenException(String message) {
        super(ErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN, message);
    }
}
