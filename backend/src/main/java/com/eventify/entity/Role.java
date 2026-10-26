package com.eventify.entity;

/**
 * Global user roles (PRD §4).
 * Stored as VARCHAR via {@link jakarta.persistence.EnumType#STRING}.
 */
public enum Role {
    SUPER_ADMIN,
    CLUB_ADMIN,
    STUDENT
}
