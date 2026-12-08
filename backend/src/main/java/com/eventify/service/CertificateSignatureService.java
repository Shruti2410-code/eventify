package com.eventify.service;

import com.eventify.entity.Certificate;

/**
 * Certificate code and verification contract (PRD §7.3).
 *
 * <p>The signature covers a canonical representation of the certificate's
 * immutable identity and issuance data. Mutable display values (names, titles)
 * and the current status are intentionally excluded: revocation is a database
 * state check, and a revoked certificate must still have a cryptographically
 * valid signature.
 */
public interface CertificateSignatureService {

    /** New unique, unguessable certificate code (random UUID string). */
    String newCode();

    /** URL-safe signature over the certificate's canonical identity payload. */
    String sign(Certificate certificate);

    /** True only if the signature matches the certificate's canonical payload. */
    boolean verify(Certificate certificate, String signature);
}
