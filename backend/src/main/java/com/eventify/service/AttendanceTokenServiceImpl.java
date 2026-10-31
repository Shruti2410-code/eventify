package com.eventify.service;

import com.eventify.exception.QrInvalidException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Placeholder implementation of {@link AttendanceTokenService} (PRD §7.2).
 *
 * <p>This class intentionally does not implement HMAC, expiry or rotation and
 * never reads {@code QR_HMAC_SECRET}. It exists only so the attendance flow can
 * be wired and tested before the developer supplies the real implementation.
 */
@Service
@Slf4j
public class AttendanceTokenServiceImpl implements AttendanceTokenService {

    private static final String PREFIX = "DEV-";

    @PostConstruct
    void warnPlaceholderActive() {
        log.warn("AttendanceTokenServiceImpl is a PLACEHOLDER — QR tokens are not signed, "
                + "do not expire and are not rotated. Implement per PRD §7.2.");
    }

    @Override
    public String generate(Long eventId, Instant now) {
        // TODO(DEV): implement per PRD §7.2
        return PREFIX + eventId;
    }

    @Override
    public Long validate(String token, Instant now) {
        // TODO(DEV): implement per PRD §7.2
        if (token == null || !token.startsWith(PREFIX)) {
            throw new QrInvalidException();
        }
        try {
            return Long.parseLong(token.substring(PREFIX.length()));
        } catch (NumberFormatException ex) {
            throw new QrInvalidException();
        }
    }
}
