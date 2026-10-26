package com.eventify.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for all Eventify business exceptions.
 * Each exception carries an {@link ErrorCode} and an HTTP status.
 */
public abstract class EventifyException extends RuntimeException {

    private final ErrorCode errorCode;
    private final HttpStatus httpStatus;

    protected EventifyException(ErrorCode errorCode, HttpStatus httpStatus, String message) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
