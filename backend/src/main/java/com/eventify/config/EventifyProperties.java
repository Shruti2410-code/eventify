package com.eventify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Binds all custom {@code eventify.*} properties from application.yml.
 * Secrets (JWT_SECRET, QR_HMAC_SECRET, CERT_HMAC_SECRET) are read
 * directly from environment variables in the services that need them —
 * they are NOT stored here.
 */
@Component
@ConfigurationProperties(prefix = "eventify")
@Getter
@Setter
public class EventifyProperties {

    private Jwt jwt = new Jwt();
    private Booking booking = new Booking();
    private Attendance attendance = new Attendance();
    private Scheduler scheduler = new Scheduler();

    @Getter
    @Setter
    public static class Jwt {
        /** JWT access-token expiry in minutes. Default 1440 (24 h). */
        private int expiryMinutes = 1440;
    }

    @Getter
    @Setter
    public static class Booking {
        /** Extra buffer (minutes) added to venue clash window. Default 0. */
        private int bufferMinutes = 0;
    }

    @Getter
    @Setter
    public static class Attendance {
        /** How long (seconds) each QR token window lasts. Default 30. */
        private int qrRotationSeconds = 30;
        /** Minutes before event start that the attendance window opens. Default 15. */
        private int openBeforeMinutes = 15;
        /** Minutes after event end that the attendance window closes. Default 30. */
        private int closeAfterMinutes = 30;
    }

    @Getter
    @Setter
    public static class Scheduler {
        /** Cron expression for the auto-complete job. Default every 5 minutes. */
        private String autoCompleteCron = "0 */5 * * * *";
    }
}
