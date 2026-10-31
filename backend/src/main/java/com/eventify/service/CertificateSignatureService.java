package com.eventify.service;

/**
 * Certificate code and verification contract (PRD §7.3).
 *
 * <p>This is developer-owned core logic. The implementation in this repository is
 * only a placeholder so the rest of the application can compile and run.
 */
public interface CertificateSignatureService {

    /** New unique, unguessable certificate code (random UUID string). */
    String newCode();

    /** Signature for a certificate code (URL-safe string). */
    String sign(String certificateCode);

    /** True only if the signature matches the code. */
    boolean verify(String certificateCode, String signature);
}
