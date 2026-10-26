package com.eventify.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * JPA entity for the {@code certificates} table (PRD §5.9).
 * PDF is generated on demand; the signature is computed (not stored).
 */
@Entity
@Table(name = "certificates",
       uniqueConstraints = {
           @UniqueConstraint(columnNames = "certificate_code"),
           @UniqueConstraint(columnNames = {"event_id", "user_id"})
       })
@Getter
@Setter
public class Certificate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "certificate_code", nullable = false, unique = true, length = 64)
    private String certificateCode;

    /**
     * Certificate status. One of {@link CertificateStatus}.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CertificateStatus status;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_reason", length = 255)
    private String revokedReason;
}
