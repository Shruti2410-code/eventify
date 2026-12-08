package com.eventify.service;

import com.eventify.config.EventifyProperties;
import com.eventify.entity.BookingStatus;
import com.eventify.entity.Event;
import com.eventify.entity.EventStatus;
import com.eventify.entity.VenueBooking;
import com.eventify.exception.ClubConflictException;
import com.eventify.exception.NotFoundException;
import com.eventify.exception.VenueConflictException;
import com.eventify.repository.ClubRepository;
import com.eventify.repository.EventRepository;
import com.eventify.repository.VenueBookingRepository;
import com.eventify.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Venue and club conflict detection (PRD §6.3, §7.1).
 *
 * <p>Both checks run inside the caller's transaction. They first take a
 * pessimistic write lock on the venue or club row, so concurrent publish/update
 * transactions for the same venue or club are serialised. The overlap queries
 * themselves are locking reads, which means a transaction that waited for the
 * lock observes rows committed while it was waiting.
 *
 * <p>Lock ordering is always venue first, then club (see
 * {@link EventService#assertNoConflicts}), which keeps the lock graph acyclic.
 */
@Service
@RequiredArgsConstructor
public class ConflictServiceImpl implements ConflictService {

    private final VenueBookingRepository venueBookingRepository;
    private final EventRepository eventRepository;
    private final VenueRepository venueRepository;
    private final ClubRepository clubRepository;
    private final EventifyProperties properties;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void assertVenueAvailable(Long venueId, Instant start, Instant end, Long excludeEventId) {
        // Serialise all conference-room style bookings for this venue. The lock is
        // held until the caller's transaction commits or rolls back.
        venueRepository.findByIdForUpdate(venueId)
                .orElseThrow(() -> new NotFoundException("Venue not found: " + venueId));

        Duration buffer = bookingBuffer();
        Instant effectiveStart = start.minus(buffer);
        Instant effectiveEnd = end.plus(buffer);

        List<VenueBooking> conflicts = venueBookingRepository.findOverlappingBookings(
                        venueId, BookingStatus.ACTIVE, effectiveStart, effectiveEnd, excludeEventId)
                .stream()
                // The query already filters these; re-checking keeps the invariant
                // (and the half-open rule) local to the service as a safety net.
                .filter(booking -> booking.getStatus() == BookingStatus.ACTIVE)
                .filter(booking -> overlaps(booking.getStartTime(), booking.getEndTime(),
                        effectiveStart, effectiveEnd))
                .filter(booking -> excludeEventId == null
                        || !excludeEventId.equals(booking.getEvent().getId()))
                .toList();

        if (!conflicts.isEmpty()) {
            Event conflicting = conflicts.get(0).getEvent();
            throw new VenueConflictException(String.format(
                    "Venue is already booked for '%s' from %s to %s",
                    conflicting.getTitle(),
                    conflicting.getStartTime(),
                    conflicting.getEndTime()));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void assertClubFree(Long clubId, Instant start, Instant end, Long excludeEventId) {
        // Serialise publishes/updates for the same club, even when different
        // venues are involved.
        clubRepository.findByIdForUpdate(clubId)
                .orElseThrow(() -> new NotFoundException("Club not found: " + clubId));

        List<Event> conflicts = eventRepository.findOverlappingEvents(
                        clubId, EventStatus.PUBLISHED, start, end, excludeEventId)
                .stream()
                .filter(event -> event.getStatus() == EventStatus.PUBLISHED)
                .filter(event -> overlaps(event.getStartTime(), event.getEndTime(), start, end))
                .filter(event -> excludeEventId == null
                        || !excludeEventId.equals(event.getId()))
                .toList();

        if (!conflicts.isEmpty()) {
            Event conflicting = conflicts.get(0);
            throw new ClubConflictException(String.format(
                    "Club already has a published event '%s' from %s to %s",
                    conflicting.getTitle(),
                    conflicting.getStartTime(),
                    conflicting.getEndTime()));
        }
    }

    /**
     * Half-open interval overlap: {@code existingStart < requestedEnd} and
     * {@code existingEnd > requestedStart}. Intervals that merely touch are
     * therefore not conflicts.
     */
    private static boolean overlaps(Instant existingStart, Instant existingEnd,
                                    Instant requestedStart, Instant requestedEnd) {
        return existingStart.isBefore(requestedEnd) && existingEnd.isAfter(requestedStart);
    }

    private Duration bookingBuffer() {
        return Duration.ofMinutes(Math.max(0, properties.getBooking().getBufferMinutes()));
    }
}
