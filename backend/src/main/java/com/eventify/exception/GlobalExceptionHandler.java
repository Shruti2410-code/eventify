package com.eventify.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Global exception handler — produces the uniform error JSON format
 * defined in PRD §8.1.
 *
 * <pre>
 * {
 *   "timestamp": "2026-10-19T10:15:30Z",
 *   "status": 409,
 *   "error": "Conflict",
 *   "code": "VENUE_CONFLICT",
 *   "message": "...",
 *   "path": "/api/events/12/publish",
 *   "fieldErrors": [ { "field": "capacity", "message": "must be greater than 0" } ]
 * }
 * </pre>
 *
 * {@code fieldErrors} is only present for 400 validation errors.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // ------------------------------------------------------------------ //
    //  Bean Validation errors (400)                                        //
    // ------------------------------------------------------------------ //

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest request) {

        List<FieldErrorDto> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new FieldErrorDto(fe.getField(), fe.getDefaultMessage()))
                .collect(Collectors.toList());

        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(HttpStatus.BAD_REQUEST.value())
                .error(HttpStatus.BAD_REQUEST.getReasonPhrase())
                .code(ErrorCode.VALIDATION_FAILED.name())
                .message("Validation failed")
                .path(request.getRequestURI())
                .fieldErrors(fieldErrors)
                .build();

        log.debug("Validation failed for {}: {}", request.getRequestURI(), fieldErrors);
        return ResponseEntity.badRequest().body(body);
    }

    // ------------------------------------------------------------------ //
    //  Eventify domain exceptions                                          //
    // ------------------------------------------------------------------ //

    @ExceptionHandler(EventifyException.class)
    public ResponseEntity<ErrorResponse> handleEventify(
            EventifyException ex, HttpServletRequest request) {

        HttpStatus status = ex.getHttpStatus();
        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .code(ex.getErrorCode().name())
                .message(ex.getMessage())
                .path(request.getRequestURI())
                .build();

        log.debug("Domain exception [{}] at {}: {}", ex.getErrorCode(), request.getRequestURI(), ex.getMessage());
        return ResponseEntity.status(status).body(body);
    }

    // ------------------------------------------------------------------ //
    //  Spring Security exceptions                                          //
    // ------------------------------------------------------------------ //

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(
            AuthenticationException ex, HttpServletRequest request) {

        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(HttpStatus.UNAUTHORIZED.value())
                .error(HttpStatus.UNAUTHORIZED.getReasonPhrase())
                .code(ErrorCode.UNAUTHORIZED.name())
                .message("Authentication required")
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {

        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(HttpStatus.FORBIDDEN.value())
                .error(HttpStatus.FORBIDDEN.getReasonPhrase())
                .code(ErrorCode.FORBIDDEN.name())
                .message("You do not have permission to perform this action")
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    // ------------------------------------------------------------------ //
    //  Malformed request body                                              //
    // ------------------------------------------------------------------ //

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleNotReadable(
            HttpMessageNotReadableException ex, HttpServletRequest request) {

        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(HttpStatus.BAD_REQUEST.value())
                .error(HttpStatus.BAD_REQUEST.getReasonPhrase())
                .code(ErrorCode.BAD_REQUEST_RULE.name())
                .message("Malformed or unreadable request body")
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {

        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(HttpStatus.BAD_REQUEST.value())
                .error(HttpStatus.BAD_REQUEST.getReasonPhrase())
                .code(ErrorCode.BAD_REQUEST_RULE.name())
                .message("Invalid parameter: " + ex.getName())
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.badRequest().body(body);
    }

    // ------------------------------------------------------------------ //
    //  Catch-all                                                           //
    // ------------------------------------------------------------------ //

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(
            Exception ex, HttpServletRequest request) {

        log.error("Unhandled exception at {}", request.getRequestURI(), ex);
        ErrorResponse body = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .error(HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase())
                .code("INTERNAL_ERROR")
                .message("An unexpected error occurred")
                .path(request.getRequestURI())
                .build();

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    // ------------------------------------------------------------------ //
    //  Inner DTOs                                                          //
    // ------------------------------------------------------------------ //

    /**
     * Top-level error response shape (PRD §8.1).
     */
    public record ErrorResponse(
            Instant timestamp,
            int status,
            String error,
            String code,
            String message,
            String path,
            List<FieldErrorDto> fieldErrors
    ) {
        public static Builder builder() { return new Builder(); }

        public static class Builder {
            private Instant timestamp;
            private int status;
            private String error;
            private String code;
            private String message;
            private String path;
            private List<FieldErrorDto> fieldErrors;

            public Builder timestamp(Instant t)       { this.timestamp = t;      return this; }
            public Builder status(int s)               { this.status = s;          return this; }
            public Builder error(String e)             { this.error = e;           return this; }
            public Builder code(String c)              { this.code = c;            return this; }
            public Builder message(String m)           { this.message = m;         return this; }
            public Builder path(String p)              { this.path = p;            return this; }
            public Builder fieldErrors(List<FieldErrorDto> fe) { this.fieldErrors = fe; return this; }

            public ErrorResponse build() {
                return new ErrorResponse(timestamp, status, error, code, message, path, fieldErrors);
            }
        }
    }

    /**
     * Per-field validation error (PRD §8.1 — appears only in 400 responses).
     */
    public record FieldErrorDto(String field, String message) {}
}
