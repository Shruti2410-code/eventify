package com.eventify.service;

import com.eventify.config.EventifyProperties;
import com.eventify.exception.QrExpiredException;
import com.eventify.exception.QrInvalidException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for HMAC-SHA256 attendance token generation and validation
 * (PRD §7.2). All time windows are driven by explicit {@link Instant} values,
 * so no sleeps are needed.
 */
class AttendanceTokenServiceImplTest {

    private static final String SECRET = "test-only-qr-hmac-secret-0123456789abcdef";
    private static final String OTHER_SECRET = "test-only-qr-hmac-secret-fedcba9876543210";
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");
    private static final int ROTATION_SECONDS = 30;

    private AttendanceTokenServiceImpl tokenService;

    @BeforeEach
    void setUp() {
        tokenService = service(SECRET, ROTATION_SECONDS);
    }

    @Test
    void validTokenRoundTripsEventIdWithoutExposingSecret() {
        Instant now = BASE.plusSeconds(5);
        String token = tokenService.generate(100L, now);

        assertThat(token).startsWith("v1:100:");
        assertThat(token).doesNotContain(SECRET);
        assertThat(tokenService.validate(token, now)).isEqualTo(100L);
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = tokenService.generate(100L, BASE);
        AttendanceTokenServiceImpl otherService = service(OTHER_SECRET, ROTATION_SECONDS);

        assertThatThrownBy(() -> otherService.validate(token, BASE))
                .isInstanceOf(QrInvalidException.class);
    }

    @Test
    void tamperedSignatureIsRejected() {
        String token = tokenService.generate(100L, BASE);
        String[] parts = token.split(":");
        char replacement = parts[3].charAt(0) == 'A' ? 'B' : 'A';
        String tampered = parts[0] + ":" + parts[1] + ":" + parts[2] + ":"
                + replacement + parts[3].substring(1);

        assertThatThrownBy(() -> tokenService.validate(tampered, BASE))
                .isInstanceOf(QrInvalidException.class);
    }

    @Test
    void modifiedEventIdIsRejected() {
        String token = tokenService.generate(100L, BASE);
        String[] parts = token.split(":");
        String tampered = parts[0] + ":101:" + parts[2] + ":" + parts[3];

        assertThatThrownBy(() -> tokenService.validate(tampered, BASE))
                .isInstanceOf(QrInvalidException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = tokenService.generate(100L, BASE);

        assertThatThrownBy(() -> tokenService.validate(token, BASE.plusSeconds(60)))
                .isInstanceOf(QrExpiredException.class);
    }

    @Test
    void tokenFromFutureWindowIsRejected() {
        String futureToken = tokenService.generate(100L, BASE.plusSeconds(60));

        assertThatThrownBy(() -> tokenService.validate(futureToken, BASE))
                .isInstanceOf(QrInvalidException.class);
    }

    @Test
    void malformedTokensAreRejected() {
        List<String> malformed = List.of(
                "",
                "   ",
                "not-a-token",
                "v1:100:0",
                "v1:100:0:",
                "v1:100:not-a-window:signature",
                "v1:not-an-event:0:signature",
                "v2:100:0:signature",
                "v1:-1:0:signature",
                "v1:100:-1:signature",
                "v1:100:0:@@@not-base64@@@"
        );

        assertThatThrownBy(() -> tokenService.validate(null, BASE))
                .isInstanceOf(QrInvalidException.class);

        for (String token : malformed) {
            assertThatThrownBy(() -> tokenService.validate(token, BASE))
                    .as("token should be rejected: %s", token)
                    .isInstanceOf(QrInvalidException.class);
        }
    }

    @Test
    void tokenRotatesAfterConfiguredInterval() {
        String startOfWindow = tokenService.generate(100L, BASE);
        String sameWindow = tokenService.generate(100L, BASE.plusSeconds(29));
        String nextWindow = tokenService.generate(100L, BASE.plusSeconds(30));

        assertThat(sameWindow).isEqualTo(startOfWindow);
        assertThat(nextWindow).isNotEqualTo(startOfWindow);
        assertThat(tokenService.validate(startOfWindow, BASE.plusSeconds(29))).isEqualTo(100L);
        assertThat(tokenService.validate(nextWindow, BASE.plusSeconds(30))).isEqualTo(100L);
    }

    @Test
    void tokenForAnotherEventReturnsTheEventEncodedInTheToken() {
        String tokenFor100 = tokenService.generate(100L, BASE);
        String tokenFor101 = tokenService.generate(101L, BASE);

        assertThat(tokenFor100).isNotEqualTo(tokenFor101);
        assertThat(tokenService.validate(tokenFor100, BASE)).isEqualTo(100L);
        assertThat(tokenService.validate(tokenFor101, BASE)).isEqualTo(101L);
    }

    @Test
    void validationAcceptsCurrentAndPreviousWindowButNotOlder() {
        // 10:00:29 is still window 0 for a 30-second rotation.
        String token = tokenService.generate(100L, BASE.plusSeconds(29));

        // Current window.
        assertThat(tokenService.validate(token, BASE.plusSeconds(29))).isEqualTo(100L);
        // Exactly the next boundary: previous window remains valid.
        assertThat(tokenService.validate(token, BASE.plusSeconds(30))).isEqualTo(100L);
        // End of the next window: previous window remains valid.
        assertThat(tokenService.validate(token, BASE.plusSeconds(59))).isEqualTo(100L);
        // Two windows later: expired.
        assertThatThrownBy(() -> tokenService.validate(token, BASE.plusSeconds(60)))
                .isInstanceOf(QrExpiredException.class);
    }

    @Test
    void missingOrInvalidSigningSecretIsRejected() {
        List<String> invalidSecrets = java.util.Arrays.asList(
                null, "", "   ", "too-short", "1234567890123456789012345678901");

        for (String secret : invalidSecrets) {
            assertThatThrownBy(() -> service(secret, ROTATION_SECONDS))
                    .as("secret should be rejected: %s", secret)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageNotContaining("too-short");
        }
    }

    @Test
    void secretOfExactlyMinimumLengthIsAccepted() {
        String minimumLengthSecret = "12345678901234567890123456789012";

        assertThatCode(() -> service(minimumLengthSecret, ROTATION_SECONDS))
                .doesNotThrowAnyException();
    }

    private AttendanceTokenServiceImpl service(String secret, int rotationSeconds) {
        EventifyProperties properties = new EventifyProperties();
        properties.getAttendance().setQrRotationSeconds(rotationSeconds);
        return new AttendanceTokenServiceImpl(secret, properties);
    }
}
