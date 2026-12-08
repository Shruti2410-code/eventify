package com.eventify.service;

import com.eventify.entity.Certificate;
import com.eventify.entity.CertificateStatus;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Deterministic unit tests for HMAC-SHA256 certificate signing (PRD §7.3).
 * No Spring context, database or real time dependency.
 */
class CertificateSignatureServiceImplTest {

    private static final String SECRET =
            "test-only-cert-hmac-secret-0123456789abcdef";
    private static final String OTHER_SECRET =
            "test-only-cert-hmac-secret-fedcba9876543210";
    private static final String CODE = "3f7c1f4e-2b1a-4c9d-8e6f-0123456789ab";
    private static final Instant ISSUED_AT = Instant.parse("2026-10-21T09:00:00Z");

    private CertificateSignatureServiceImpl signatureService;

    @BeforeEach
    void setUp() {
        signatureService = service(SECRET);
    }

    @Test
    void validSignatureIsUrlSafeAndVerifies() {
        String signature = signatureService.sign(certificate());

        assertThat(signature).isNotEqualTo("DEV");
        assertThat(signature).matches("[A-Za-z0-9_-]+");
        assertThat(signature).doesNotContain("=");
        assertThat(signatureService.verify(certificate(), signature)).isTrue();
    }

    @Test
    void signatureMatchesTheDocumentedCanonicalPayload() throws Exception {
        String canonicalPayload = "eventify-certificate-v1"
                + "\ncode=" + CODE
                + "\neventId=100"
                + "\nuserId=7"
                + "\nissuedAtEpochMillis=" + ISSUED_AT.toEpochMilli();

        assertThat(signatureService.sign(certificate()))
                .isEqualTo(hmacBase64Url(canonicalPayload, SECRET));
    }

    @Test
    void incorrectSignatureIsRejected() {
        String signature = signatureService.sign(certificate());
        char replacement = signature.charAt(0) == 'A' ? 'B' : 'A';
        String tampered = replacement + signature.substring(1);

        assertThat(signatureService.verify(certificate(), tampered)).isFalse();
    }

    @Test
    void signatureFromAnotherCertificateIsRejected() {
        String signature = signatureService.sign(certificate());

        Certificate other = certificate();
        other.setCertificateCode("84b0d3aa-9c52-4f6e-a1b3-9876543210fe");

        assertThat(signatureService.verify(other, signature)).isFalse();
    }

    @Test
    void modifiedCertificateCodeIsRejected() {
        Certificate certificate = certificate();
        String signature = signatureService.sign(certificate);

        certificate.setCertificateCode("84b0d3aa-9c52-4f6e-a1b3-9876543210fe");

        assertThat(signatureService.verify(certificate, signature)).isFalse();
    }

    @Test
    void modifiedStudentIdentityIsRejected() {
        Certificate certificate = certificate();
        String signature = signatureService.sign(certificate);

        certificate.getUser().setId(8L);

        assertThat(signatureService.verify(certificate, signature)).isFalse();
    }

    @Test
    void modifiedEventIdentityIsRejected() {
        Certificate certificate = certificate();
        String signature = signatureService.sign(certificate);

        certificate.getEvent().setId(101L);

        assertThat(signatureService.verify(certificate, signature)).isFalse();
    }

    @Test
    void modifiedIssuedAtIsRejected() {
        Certificate certificate = certificate();
        String signature = signatureService.sign(certificate);

        certificate.setIssuedAt(ISSUED_AT.plusMillis(1));

        assertThat(signatureService.verify(certificate, signature)).isFalse();
    }

    @Test
    void missingBlankOrMalformedSignatureIsRejected() {
        Certificate certificate = certificate();

        assertThat(signatureService.verify(certificate, null)).isFalse();
        assertThat(signatureService.verify(certificate, "")).isFalse();
        assertThat(signatureService.verify(certificate, "   ")).isFalse();

        List<String> malformed = List.of(
                "not base64",
                "%%%not-base64%%%",
                "====",
                "A",
                "AAAA");
        for (String signature : malformed) {
            assertThat(signatureService.verify(certificate, signature))
                    .as("signature should be rejected: %s", signature)
                    .isFalse();
        }
    }

    @Test
    void signatureMadeWithAnotherSecretIsRejected() {
        String signature = signatureService.sign(certificate());

        assertThat(service(OTHER_SECRET).verify(certificate(), signature)).isFalse();
    }

    @Test
    void signingIsDeterministicForTheSameCertificate() {
        assertThat(signatureService.sign(certificate()))
                .isEqualTo(signatureService.sign(certificate()));
    }

    @Test
    void mutableDisplayFieldsAndStatusDoNotAffectTheSignature() {
        Certificate certificate = certificate();
        String signature = signatureService.sign(certificate);

        certificate.getUser().setName("Renamed Student");
        certificate.getEvent().setTitle("Renamed Event");
        certificate.setStatus(CertificateStatus.REVOKED);

        assertThat(signatureService.verify(certificate, signature)).isTrue();
    }

    @Test
    void verifyFailsClosedWhenCertificateIdentityDataIsMissing() {
        Certificate certificate = certificate();
        String signature = signatureService.sign(certificate);

        certificate.setIssuedAt(null);

        assertThat(signatureService.verify(certificate, signature)).isFalse();
    }

    @Test
    void signRejectsCertificateWithoutIdentityData() {
        Certificate certificate = certificate();
        certificate.getUser().setId(null);

        assertThatThrownBy(() -> signatureService.sign(certificate))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(SECRET);
    }

    @Test
    void newCodeReturnsUniqueRandomUuid() {
        String first = signatureService.newCode();
        String second = signatureService.newCode();

        assertThat(first).matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
        assertThat(second).isNotEqualTo(first);
    }

    @Test
    void missingSecretIsRejected() {
        assertThatThrownBy(() -> service(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CERT_HMAC_SECRET");
    }

    @Test
    void blankSecretIsRejected() {
        for (String secret : List.of("", "   ")) {
            assertThatThrownBy(() -> service(secret))
                    .as("secret should be rejected: '%s'", secret)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("CERT_HMAC_SECRET");
        }
    }

    @Test
    void tooShortSecretIsRejectedWithoutLeakingIt() {
        String shortSecret = "1234567890123456789012345678901"; // 31 bytes

        assertThatThrownBy(() -> service(shortSecret))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 32 bytes")
                .hasMessageNotContaining(shortSecret);
    }

    @Test
    void secretOfExactlyMinimumLengthIsAccepted() {
        String minimumLengthSecret = "12345678901234567890123456789012"; // 32 bytes

        assertThatCode(() -> service(minimumLengthSecret))
                .doesNotThrowAnyException();
    }

    private CertificateSignatureServiceImpl service(String secret) {
        return new CertificateSignatureServiceImpl(secret);
    }

    private Certificate certificate() {
        Club club = new Club();
        club.setId(10L);
        club.setName("Tech Club");

        Event event = new Event();
        event.setId(100L);
        event.setClub(club);
        event.setTitle("Test Event");
        event.setStartTime(Instant.parse("2026-10-20T10:00:00Z"));

        User holder = new User();
        holder.setId(7L);
        holder.setName("Student One");
        holder.setRollNumber("R001");

        Certificate certificate = new Certificate();
        certificate.setId(300L);
        certificate.setEvent(event);
        certificate.setUser(holder);
        certificate.setCertificateCode(CODE);
        certificate.setStatus(CertificateStatus.ISSUED);
        certificate.setIssuedAt(ISSUED_AT);
        return certificate;
    }

    private static String hmacBase64Url(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }
}
