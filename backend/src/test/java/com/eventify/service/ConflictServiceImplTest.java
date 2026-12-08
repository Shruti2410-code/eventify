package com.eventify.service;

import com.eventify.config.EventifyProperties;
import com.eventify.entity.BookingStatus;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Venue;
import com.eventify.entity.VenueBooking;
import com.eventify.exception.ClubConflictException;
import com.eventify.exception.NotFoundException;
import com.eventify.exception.VenueConflictException;
import com.eventify.repository.ClubRepository;
import com.eventify.repository.EventRepository;
import com.eventify.repository.VenueBookingRepository;
import com.eventify.repository.VenueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for venue/club conflict detection (PRD §6.3, §7.1).
 *
 * <p>The repository is mocked; the service deliberately re-applies the
 * half-open overlap, status and exclusion filters so these rules are exercised
 * directly here as well as in the JPQL queries.
 */
@ExtendWith(MockitoExtension.class)
class ConflictServiceImplTest {

    private static final Instant BASE = Instant.parse("2026-11-14T10:00:00Z");
    private static final Long VENUE_ID = 20L;
    private static final Long CLUB_ID = 10L;

    @Mock
    private VenueBookingRepository venueBookingRepository;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private VenueRepository venueRepository;
    @Mock
    private ClubRepository clubRepository;

    private EventifyProperties properties;
    private ConflictServiceImpl conflictService;

    @BeforeEach
    void setUp() {
        properties = new EventifyProperties();
        conflictService = new ConflictServiceImpl(
                venueBookingRepository, eventRepository, venueRepository, clubRepository, properties);
    }

    // ------------------------------------------------------------------ //
    //  Venue conflicts                                                    //
    // ------------------------------------------------------------------ //

    @Test
    void venueOverlappingActiveBookingIsRejected() {
        Instant existingStart = BASE.minusSeconds(1_800);
        Instant existingEnd = BASE.plusSeconds(1_800);
        Instant requestedEnd = BASE.plusSeconds(3_600);

        Event existingEvent = event(100L, EventStatus.PUBLISHED, "AI Workshop",
                existingStart, existingEnd);
        VenueBooking existingBooking = booking(500L, existingEvent, existingStart, existingEnd,
                BookingStatus.ACTIVE);

        stubVenueLock();
        when(venueBookingRepository.findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, requestedEnd, null))
                .thenReturn(List.of(existingBooking));

        assertThatThrownBy(() -> conflictService.assertVenueAvailable(
                VENUE_ID, BASE, requestedEnd, null))
                .isInstanceOf(VenueConflictException.class)
                .hasMessageContaining("AI Workshop")
                .hasMessageContaining(existingStart.toString())
                .hasMessageContaining(existingEnd.toString());
    }

    @Test
    void venueNonOverlappingBookingIsAllowed() {
        Instant existingStart = BASE.minusSeconds(7_200);
        Instant existingEnd = BASE.minusSeconds(3_600);
        Instant requestedEnd = BASE.plusSeconds(3_600);

        Event existingEvent = event(100L, EventStatus.PUBLISHED, "Morning Talk",
                existingStart, existingEnd);
        VenueBooking existingBooking = booking(500L, existingEvent, existingStart, existingEnd,
                BookingStatus.ACTIVE);

        stubVenueLock();
        when(venueBookingRepository.findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, requestedEnd, null))
                .thenReturn(List.of(existingBooking));

        assertThatCode(() -> conflictService.assertVenueAvailable(
                VENUE_ID, BASE, requestedEnd, null))
                .doesNotThrowAnyException();
    }

    @Test
    void venueBackToBackBookingIsAllowed() {
        Instant existingStart = BASE.minusSeconds(3_600);
        Instant existingEnd = BASE; // ends exactly when the requested slot starts
        Instant requestedEnd = BASE.plusSeconds(3_600);

        Event existingEvent = event(100L, EventStatus.PUBLISHED, "Morning Talk",
                existingStart, existingEnd);
        VenueBooking existingBooking = booking(500L, existingEvent, existingStart, existingEnd,
                BookingStatus.ACTIVE);

        stubVenueLock();
        when(venueBookingRepository.findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, requestedEnd, null))
                .thenReturn(List.of(existingBooking));

        assertThatCode(() -> conflictService.assertVenueAvailable(
                VENUE_ID, BASE, requestedEnd, null))
                .doesNotThrowAnyException();
    }

    @Test
    void cancelledVenueBookingIsIgnored() {
        Instant existingStart = BASE.minusSeconds(1_800);
        Instant existingEnd = BASE.plusSeconds(1_800);
        Instant requestedEnd = BASE.plusSeconds(3_600);

        Event existingEvent = event(100L, EventStatus.CANCELLED, "Cancelled Workshop",
                existingStart, existingEnd);
        VenueBooking cancelledBooking = booking(500L, existingEvent, existingStart, existingEnd,
                BookingStatus.CANCELLED);

        stubVenueLock();
        when(venueBookingRepository.findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, requestedEnd, null))
                .thenReturn(List.of(cancelledBooking));

        assertThatCode(() -> conflictService.assertVenueAvailable(
                VENUE_ID, BASE, requestedEnd, null))
                .doesNotThrowAnyException();

        verify(venueBookingRepository).findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, requestedEnd, null);
    }

    @Test
    void venueCheckExcludesEventBeingUpdated() {
        Instant existingStart = BASE.minusSeconds(1_800);
        Instant existingEnd = BASE.plusSeconds(1_800);
        Instant requestedEnd = BASE.plusSeconds(3_600);
        Long excludedEventId = 100L;

        Event sameEvent = event(excludedEventId, EventStatus.PUBLISHED, "Event Being Edited",
                existingStart, existingEnd);
        VenueBooking ownBooking = booking(500L, sameEvent, existingStart, existingEnd,
                BookingStatus.ACTIVE);

        stubVenueLock();
        when(venueBookingRepository.findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, requestedEnd, excludedEventId))
                .thenReturn(List.of(ownBooking));

        assertThatCode(() -> conflictService.assertVenueAvailable(
                VENUE_ID, BASE, requestedEnd, excludedEventId))
                .doesNotThrowAnyException();

        verify(venueBookingRepository).findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, requestedEnd, excludedEventId);
    }

    @Test
    void venueLockIsTakenBeforeOverlapQuery() {
        stubVenueLock();
        when(venueBookingRepository.findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, BASE, BASE.plusSeconds(3_600), null))
                .thenReturn(List.of());

        conflictService.assertVenueAvailable(VENUE_ID, BASE, BASE.plusSeconds(3_600), null);

        InOrder order = inOrder(venueRepository, venueBookingRepository);
        order.verify(venueRepository).findByIdForUpdate(VENUE_ID);
        order.verify(venueBookingRepository).findOverlappingBookings(
                eq(VENUE_ID), eq(BookingStatus.ACTIVE), eq(BASE),
                eq(BASE.plusSeconds(3_600)), isNull());
    }

    @Test
    void venueBufferExpandsTheCheckedWindow() {
        properties.getBooking().setBufferMinutes(15);
        Instant requestedStart = BASE.plusSeconds(3_600);
        Instant requestedEnd = requestedStart.plusSeconds(3_600);

        // Existing booking ends 10 minutes before the requested start, so it only
        // conflicts because of the 15-minute buffer.
        Instant existingStart = BASE;
        Instant existingEnd = requestedStart.minusSeconds(600);
        Event existingEvent = event(100L, EventStatus.PUBLISHED, "Setup",
                existingStart, existingEnd);
        VenueBooking existingBooking = booking(500L, existingEvent, existingStart, existingEnd,
                BookingStatus.ACTIVE);

        Instant bufferedStart = requestedStart.minusSeconds(900);
        Instant bufferedEnd = requestedEnd.plusSeconds(900);

        stubVenueLock();
        when(venueBookingRepository.findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, bufferedStart, bufferedEnd, null))
                .thenReturn(List.of(existingBooking));

        assertThatThrownBy(() -> conflictService.assertVenueAvailable(
                VENUE_ID, requestedStart, requestedEnd, null))
                .isInstanceOf(VenueConflictException.class);

        verify(venueBookingRepository).findOverlappingBookings(
                VENUE_ID, BookingStatus.ACTIVE, bufferedStart, bufferedEnd, null);
    }

    @Test
    void venueCheckFailsForUnknownVenue() {
        when(venueRepository.findByIdForUpdate(VENUE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> conflictService.assertVenueAvailable(
                VENUE_ID, BASE, BASE.plusSeconds(3_600), null))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Venue not found");
    }

    // ------------------------------------------------------------------ //
    //  Club conflicts                                                     //
    // ------------------------------------------------------------------ //

    @Test
    void clubOverlappingPublishedEventIsRejected() {
        Instant existingStart = BASE.minusSeconds(1_800);
        Instant existingEnd = BASE.plusSeconds(1_800);
        Instant requestedEnd = BASE.plusSeconds(3_600);

        Event existingEvent = event(100L, EventStatus.PUBLISHED, "Cultural Night",
                existingStart, existingEnd);

        stubClubLock();
        when(eventRepository.findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, requestedEnd, null))
                .thenReturn(List.of(existingEvent));

        assertThatThrownBy(() -> conflictService.assertClubFree(
                CLUB_ID, BASE, requestedEnd, null))
                .isInstanceOf(ClubConflictException.class)
                .hasMessageContaining("Cultural Night")
                .hasMessageContaining(existingStart.toString())
                .hasMessageContaining(existingEnd.toString());
    }

    @Test
    void clubNonOverlappingEventIsAllowed() {
        Instant existingStart = BASE.plusSeconds(7_200);
        Instant existingEnd = BASE.plusSeconds(10_800);
        Instant requestedEnd = BASE.plusSeconds(3_600);

        Event existingEvent = event(100L, EventStatus.PUBLISHED, "Later Event",
                existingStart, existingEnd);

        stubClubLock();
        when(eventRepository.findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, requestedEnd, null))
                .thenReturn(List.of(existingEvent));

        assertThatCode(() -> conflictService.assertClubFree(
                CLUB_ID, BASE, requestedEnd, null))
                .doesNotThrowAnyException();
    }

    @Test
    void clubBackToBackEventIsAllowed() {
        Instant existingStart = BASE.plusSeconds(3_600);
        Instant existingEnd = BASE.plusSeconds(7_200);
        Instant requestedEnd = BASE.plusSeconds(3_600); // ends exactly when the next starts

        Event existingEvent = event(100L, EventStatus.PUBLISHED, "Later Event",
                existingStart, existingEnd);

        stubClubLock();
        when(eventRepository.findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, requestedEnd, null))
                .thenReturn(List.of(existingEvent));

        assertThatCode(() -> conflictService.assertClubFree(
                CLUB_ID, BASE, requestedEnd, null))
                .doesNotThrowAnyException();
    }

    @Test
    void clubIgnoresNonPublishedEvents() {
        Instant existingStart = BASE.minusSeconds(1_800);
        Instant existingEnd = BASE.plusSeconds(1_800);
        Instant requestedEnd = BASE.plusSeconds(3_600);

        Event draft = event(100L, EventStatus.DRAFT, "Draft Event",
                existingStart, existingEnd);
        Event cancelled = event(101L, EventStatus.CANCELLED, "Cancelled Event",
                existingStart, existingEnd);
        Event completed = event(102L, EventStatus.COMPLETED, "Completed Event",
                existingStart, existingEnd);

        stubClubLock();
        when(eventRepository.findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, requestedEnd, null))
                .thenReturn(List.of(draft, cancelled, completed));

        assertThatCode(() -> conflictService.assertClubFree(
                CLUB_ID, BASE, requestedEnd, null))
                .doesNotThrowAnyException();

        verify(eventRepository).findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, requestedEnd, null);
    }

    @Test
    void clubCheckExcludesEventBeingUpdated() {
        Instant existingStart = BASE.minusSeconds(1_800);
        Instant existingEnd = BASE.plusSeconds(1_800);
        Instant requestedEnd = BASE.plusSeconds(3_600);
        Long excludedEventId = 100L;

        Event sameEvent = event(excludedEventId, EventStatus.PUBLISHED, "Event Being Edited",
                existingStart, existingEnd);

        stubClubLock();
        when(eventRepository.findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, requestedEnd, excludedEventId))
                .thenReturn(List.of(sameEvent));

        assertThatCode(() -> conflictService.assertClubFree(
                CLUB_ID, BASE, requestedEnd, excludedEventId))
                .doesNotThrowAnyException();

        verify(eventRepository).findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, requestedEnd, excludedEventId);
    }

    @Test
    void clubLockIsTakenBeforeOverlapQuery() {
        stubClubLock();
        when(eventRepository.findOverlappingEvents(
                CLUB_ID, EventStatus.PUBLISHED, BASE, BASE.plusSeconds(3_600), null))
                .thenReturn(List.of());

        conflictService.assertClubFree(CLUB_ID, BASE, BASE.plusSeconds(3_600), null);

        InOrder order = inOrder(clubRepository, eventRepository);
        order.verify(clubRepository).findByIdForUpdate(CLUB_ID);
        order.verify(eventRepository).findOverlappingEvents(
                eq(CLUB_ID), eq(EventStatus.PUBLISHED), eq(BASE),
                eq(BASE.plusSeconds(3_600)), isNull());
    }

    @Test
    void clubCheckFailsForUnknownClub() {
        when(clubRepository.findByIdForUpdate(CLUB_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> conflictService.assertClubFree(
                CLUB_ID, BASE, BASE.plusSeconds(3_600), null))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Club not found");
    }

    // ------------------------------------------------------------------ //
    //  Helpers                                                            //
    // ------------------------------------------------------------------ //

    private void stubVenueLock() {
        when(venueRepository.findByIdForUpdate(VENUE_ID)).thenReturn(Optional.of(venue(VENUE_ID)));
    }

    private void stubClubLock() {
        when(clubRepository.findByIdForUpdate(CLUB_ID)).thenReturn(Optional.of(club(CLUB_ID)));
    }

    private Venue venue(Long id) {
        Venue venue = new Venue();
        venue.setId(id);
        venue.setName("Main Hall");
        venue.setCapacity(100);
        venue.setActive(true);
        return venue;
    }

    private Club club(Long id) {
        Club club = new Club();
        club.setId(id);
        club.setName("Tech Club");
        club.setActive(true);
        return club;
    }

    private Event event(Long id, EventStatus status, String title, Instant start, Instant end) {
        Event event = new Event();
        event.setId(id);
        event.setTitle(title);
        event.setCategory(EventCategory.TECHNICAL);
        event.setStatus(status);
        event.setStartTime(start);
        event.setEndTime(end);
        event.setRegistrationDeadline(start.minusSeconds(600));
        event.setCapacity(50);
        return event;
    }

    private VenueBooking booking(Long id, Event event, Instant start, Instant end,
                                 BookingStatus status) {
        VenueBooking booking = new VenueBooking();
        booking.setId(id);
        booking.setEvent(event);
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setStatus(status);
        return booking;
    }
}
