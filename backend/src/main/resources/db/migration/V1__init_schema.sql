-- V1__init_schema.sql
-- Eventify — initial schema (all tables from PRD §5)
-- All timestamps stored in UTC using DATETIME(6).
-- Enums stored as VARCHAR per PRD convention.

-- ============================================================
-- 5.1  users
-- ============================================================
CREATE TABLE users (
    id            BIGINT          NOT NULL AUTO_INCREMENT,
    name          VARCHAR(100)    NOT NULL,
    email         VARCHAR(150)    NOT NULL,
    password_hash VARCHAR(100)    NOT NULL,
    role          VARCHAR(20)     NOT NULL
                  COMMENT 'SUPER_ADMIN | CLUB_ADMIN | STUDENT',
    roll_number   VARCHAR(30)     NULL,
    department    VARCHAR(80)     NULL,
    year_of_study TINYINT         NULL
                  COMMENT '1 to 5',
    active        BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at    DATETIME(6)     NOT NULL,

    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email       UNIQUE (email),
    CONSTRAINT uq_users_roll_number UNIQUE (roll_number)
);

-- ============================================================
-- 5.2  clubs
-- ============================================================
CREATE TABLE clubs (
    id          BIGINT          NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100)    NOT NULL,
    description VARCHAR(500)    NULL,
    active      BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at  DATETIME(6)     NOT NULL,

    CONSTRAINT pk_clubs  PRIMARY KEY (id),
    CONSTRAINT uq_clubs_name UNIQUE (name)
);

-- ============================================================
-- 5.3  club_members
-- ============================================================
CREATE TABLE club_members (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    club_id     BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL,
    member_role VARCHAR(20)  NOT NULL
                COMMENT 'ADMIN | MEMBER',
    created_at  DATETIME(6)  NOT NULL,

    CONSTRAINT pk_club_members            PRIMARY KEY (id),
    CONSTRAINT uq_club_members_club_user  UNIQUE (club_id, user_id),
    CONSTRAINT fk_club_members_club       FOREIGN KEY (club_id) REFERENCES clubs (id),
    CONSTRAINT fk_club_members_user       FOREIGN KEY (user_id) REFERENCES users (id)
);

-- ============================================================
-- 5.4  venues
-- ============================================================
CREATE TABLE venues (
    id          BIGINT          NOT NULL AUTO_INCREMENT,
    name        VARCHAR(100)    NOT NULL,
    building    VARCHAR(100)    NULL,
    capacity    INT             NOT NULL,
    description VARCHAR(500)    NULL,
    active      BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at  DATETIME(6)     NOT NULL,

    CONSTRAINT pk_venues      PRIMARY KEY (id),
    CONSTRAINT uq_venues_name UNIQUE (name),
    CONSTRAINT ck_venues_capacity CHECK (capacity > 0)
);

-- ============================================================
-- 5.5  events
-- ============================================================
CREATE TABLE events (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    club_id               BIGINT        NOT NULL,
    title                 VARCHAR(150)  NOT NULL,
    description           TEXT          NULL,
    category              VARCHAR(20)   NOT NULL
                          COMMENT 'TECHNICAL | CULTURAL | SPORTS | WORKSHOP | SEMINAR | OTHER',
    venue_id              BIGINT        NOT NULL,
    start_time            DATETIME(6)   NOT NULL,
    end_time              DATETIME(6)   NOT NULL,
    registration_deadline DATETIME(6)   NOT NULL,
    capacity              INT           NOT NULL,
    status                VARCHAR(20)   NOT NULL
                          COMMENT 'DRAFT | PUBLISHED | CANCELLED | COMPLETED',
    created_by            BIGINT        NOT NULL,
    created_at            DATETIME(6)   NOT NULL,
    updated_at            DATETIME(6)   NOT NULL,

    CONSTRAINT pk_events          PRIMARY KEY (id),
    CONSTRAINT fk_events_club     FOREIGN KEY (club_id)     REFERENCES clubs  (id),
    CONSTRAINT fk_events_venue    FOREIGN KEY (venue_id)    REFERENCES venues (id),
    CONSTRAINT fk_events_creator  FOREIGN KEY (created_by)  REFERENCES users  (id),
    CONSTRAINT ck_events_capacity CHECK (capacity > 0)
);

CREATE INDEX idx_events_club_id               ON events (club_id);
CREATE INDEX idx_events_venue_start_end       ON events (venue_id, start_time, end_time);
CREATE INDEX idx_events_status_start          ON events (status, start_time);

-- ============================================================
-- 5.6  venue_bookings
-- ============================================================
CREATE TABLE venue_bookings (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    venue_id   BIGINT       NOT NULL,
    event_id   BIGINT       NOT NULL,
    start_time DATETIME(6)  NOT NULL,
    end_time   DATETIME(6)  NOT NULL,
    status     VARCHAR(20)  NOT NULL
               COMMENT 'ACTIVE | CANCELLED',
    created_at DATETIME(6)  NOT NULL,

    CONSTRAINT pk_venue_bookings          PRIMARY KEY (id),
    CONSTRAINT uq_venue_bookings_event    UNIQUE  (event_id),
    CONSTRAINT fk_venue_bookings_venue    FOREIGN KEY (venue_id)  REFERENCES venues (id),
    CONSTRAINT fk_venue_bookings_event    FOREIGN KEY (event_id)  REFERENCES events (id),
    CONSTRAINT ck_venue_bookings_times    CHECK (end_time > start_time)
);

CREATE INDEX idx_venue_bookings_venue_status_times
    ON venue_bookings (venue_id, status, start_time, end_time);

-- ============================================================
-- 5.7  registrations
-- ============================================================
CREATE TABLE registrations (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    event_id      BIGINT       NOT NULL,
    user_id       BIGINT       NOT NULL,
    status        VARCHAR(20)  NOT NULL
                  COMMENT 'REGISTERED | CANCELLED',
    registered_at DATETIME(6)  NOT NULL,
    cancelled_at  DATETIME(6)  NULL,

    CONSTRAINT pk_registrations              PRIMARY KEY (id),
    CONSTRAINT uq_registrations_event_user   UNIQUE (event_id, user_id),
    CONSTRAINT fk_registrations_event        FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT fk_registrations_user         FOREIGN KEY (user_id)  REFERENCES users  (id)
);

-- ============================================================
-- 5.8  attendance
-- ============================================================
CREATE TABLE attendance (
    id        BIGINT       NOT NULL AUTO_INCREMENT,
    event_id  BIGINT       NOT NULL,
    user_id   BIGINT       NOT NULL,
    marked_at DATETIME(6)  NOT NULL,
    method    VARCHAR(10)  NOT NULL
              COMMENT 'QR | MANUAL',
    marked_by BIGINT       NULL
              COMMENT 'set for MANUAL attendance',

    CONSTRAINT pk_attendance             PRIMARY KEY (id),
    CONSTRAINT uq_attendance_event_user  UNIQUE (event_id, user_id),
    CONSTRAINT fk_attendance_event       FOREIGN KEY (event_id)  REFERENCES events (id),
    CONSTRAINT fk_attendance_user        FOREIGN KEY (user_id)   REFERENCES users  (id),
    CONSTRAINT fk_attendance_marked_by   FOREIGN KEY (marked_by) REFERENCES users  (id)
);

-- ============================================================
-- 5.9  certificates
-- ============================================================
CREATE TABLE certificates (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    event_id         BIGINT        NOT NULL,
    user_id          BIGINT        NOT NULL,
    certificate_code VARCHAR(64)   NOT NULL,
    status           VARCHAR(10)   NOT NULL
                     COMMENT 'ISSUED | REVOKED',
    issued_at        DATETIME(6)   NOT NULL,
    revoked_at       DATETIME(6)   NULL,
    revoked_reason   VARCHAR(255)  NULL,

    CONSTRAINT pk_certificates               PRIMARY KEY (id),
    CONSTRAINT uq_certificates_code          UNIQUE (certificate_code),
    CONSTRAINT uq_certificates_event_user    UNIQUE (event_id, user_id),
    CONSTRAINT fk_certificates_event         FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT fk_certificates_user          FOREIGN KEY (user_id)  REFERENCES users  (id)
);
