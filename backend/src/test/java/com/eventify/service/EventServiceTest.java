package com.eventify.service;

import com.eventify.dto.request.EventRequest;
import com.eventify.dto.response.EventDto;
import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.VenueDto;
import com.eventify.entity.BookingStatus;
import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.entity.Venue;
import com.eventify.entity.VenueBooking;
import com.eventify.exception.BadRequestException;
import com.eventify.exception.ClubConflictException;
import com.eventify.exception.ForbiddenException;
import com.eventify.exception.InvalidEventStateException;
import com.eventify.exception.NotFoundException;
import com.eventify.exception.VenueConflictException;
import com.eventify.repository.ClubRepository;
import com.eventify.repository.EventRepository;
import com.eventify.repository.VenueBookingRepository;
import com.eventify.repository.VenueRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests for event validation (§6.2), lifecycle (§6.1),
 * visibility and club ownership. No Spring context, no database.
 */
@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;
    @Mock
    private ClubRepository clubRepository;
    @Mock
    private VenueRepository venueRepository;
    @Mock
    private VenueBookingRepository venueBookingRepository;
    @Mock
    private ConflictService conflictService;
    @Mock
    private ClubAccessService clubAccessService;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private EventMapper eventMapper;

    @InjectMocks
    private EventService eventService;

    // ------------------------------------------------------------------ //
    //  Create / validation                                               //
    // ------------------------------------------------------------------ //

    @Test
    void createStartsAsDraftWithCurrentUserAsCreator() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        EventRequest request = request(10L, 20L, start, start.plusSeconds(7_200),
                start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));
        when(eventRepository.save(any(Event.class))).thenAnswer(invocation -> {
            Event saved = invocation.getArgument(0);
            saved.setId(99L);
            return saved;
        });
        when(eventMapper.toDto(any(Event.class), eq(admin))).thenReturn(eventDto(99L));

        EventDto result = eventService.create(request);

        assertThat(result.id()).isEqualTo(99L);
        ArgumentCaptor<Event> eventCaptor = ArgumentCaptor.forClass(Event.class);
        verify(eventRepository).save(eventCaptor.capture());
        Event saved = eventCaptor.getValue();
        assertThat(saved.getStatus()).isEqualTo(EventStatus.DRAFT);
        assertThat(saved.getCreatedBy()).isSameAs(admin);
        assertThat(saved.getClub()).isSameAs(club);
        assertThat(saved.getVenue()).isSameAs(venue);
        assertThat(saved.getTitle()).isEqualTo("Test Event");
        assertThat(saved.getCapacity()).isEqualTo(50);
        verify(clubAccessService).assertCanManage(admin, 10L);
    }

    @Test
    void createRejectsEndBeforeStart() {
        Instant start = Instant.now().plusSeconds(3_600);
        assertCreateValidationFails(
                request(10L, 20L, start, start.minusSeconds(60), start.minusSeconds(600), 50),
                "End time must be after start time");
    }

    @Test
    void createRejectsEventShorterThanFifteenMinutes() {
        Instant start = Instant.now().plusSeconds(3_600);
        assertCreateValidationFails(
                request(10L, 20L, start, start.plusSeconds(14 * 60),
                        start.minusSeconds(600), 50),
                "at least 15 minutes");
    }

    @Test
    void createRejectsPastStartTime() {
        Instant start = Instant.now().minusSeconds(600);
        assertCreateValidationFails(
                request(10L, 20L, start, start.plusSeconds(3_600),
                        start.minusSeconds(600), 50),
                "Start time must be in the future");
    }

    @Test
    void createRejectsDeadlineAfterStart() {
        Instant start = Instant.now().plusSeconds(3_600);
        assertCreateValidationFails(
                request(10L, 20L, start, start.plusSeconds(3_600),
                        start.plusSeconds(60), 50),
                "Registration deadline must be on or before the start time");
    }

    @Test
    void createRejectsCapacityAboveVenueCapacity() {
        Instant start = Instant.now().plusSeconds(3_600);
        assertCreateValidationFails(
                request(10L, 20L, start, start.plusSeconds(3_600),
                        start.minusSeconds(600), 101),
                "venue capacity");
    }

    @Test
    void createRejectsInactiveVenue() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, false, 100);
        Instant start = Instant.now().plusSeconds(3_600);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));

        assertThatThrownBy(() -> eventService.create(
                request(10L, 20L, start, start.plusSeconds(3_600),
                        start.minusSeconds(600), 50)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("venue is not active");

        verify(eventRepository, never()).save(any(Event.class));
    }

    @Test
    void createRejectsInactiveClub() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, false);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));

        assertThatThrownBy(() -> eventService.create(
                request(10L, 20L, start, start.plusSeconds(3_600),
                        start.minusSeconds(600), 50)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("club is not active");

        verify(eventRepository, never()).save(any(Event.class));
    }

    @Test
    void createRejectsClubAdminWhoDoesNotAdministerTheClub() {
        User clubAdmin = user(2L, Role.CLUB_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);

        when(currentUserService.getCurrentUser()).thenReturn(clubAdmin);
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));
        doThrow(new ForbiddenException("not your club"))
                .when(clubAccessService).assertCanManage(clubAdmin, 10L);

        assertThatThrownBy(() -> eventService.create(
                request(10L, 20L, start, start.plusSeconds(3_600),
                        start.minusSeconds(600), 50)))
                .isInstanceOf(ForbiddenException.class);

        verify(eventRepository, never()).save(any(Event.class));
    }

    // ------------------------------------------------------------------ //
    //  Publish / update                                                   //
    // ------------------------------------------------------------------ //

    @Test
    void publishCreatesActiveBookingAndSetsPublished() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.DRAFT, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));
        when(venueBookingRepository.findByEventId(50L)).thenReturn(Optional.empty());
        when(eventRepository.save(any(Event.class))).thenAnswer(i -> i.getArgument(0));
        when(eventMapper.toDto(any(Event.class), eq(admin))).thenReturn(eventDto(50L));

        eventService.publish(50L);

        verify(conflictService).assertVenueAvailable(20L, event.getStartTime(), event.getEndTime(), 50L);
        verify(conflictService).assertClubFree(10L, event.getStartTime(), event.getEndTime(), 50L);

        ArgumentCaptor<VenueBooking> bookingCaptor = ArgumentCaptor.forClass(VenueBooking.class);
        verify(venueBookingRepository).save(bookingCaptor.capture());
        VenueBooking booking = bookingCaptor.getValue();
        assertThat(booking.getEvent()).isSameAs(event);
        assertThat(booking.getVenue()).isSameAs(venue);
        assertThat(booking.getStartTime()).isEqualTo(event.getStartTime());
        assertThat(booking.getEndTime()).isEqualTo(event.getEndTime());
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ACTIVE);
        assertThat(event.getStatus()).isEqualTo(EventStatus.PUBLISHED);
    }

    @Test
    void publishRejectsNonDraftEvent() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.publish(50L))
                .isInstanceOf(InvalidEventStateException.class);

        verify(conflictService, never())
                .assertVenueAvailable(any(), any(), any(), any());
        verify(venueBookingRepository, never()).save(any(VenueBooking.class));
    }

    @Test
    void publishRejectsEventWhoseStartHasPassed() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().minusSeconds(3_600);
        Event event = event(50L, EventStatus.DRAFT, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.publish(50L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("future");

        verify(venueBookingRepository, never()).save(any(VenueBooking.class));
    }

    @Test
    void updateOfPublishedEventRunsConflictChecksAndUpdatesBooking() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant oldStart = Instant.now().plusSeconds(3_600);
        Instant newStart = Instant.now().plusSeconds(7_200);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, oldStart,
                oldStart.plusSeconds(3_600), oldStart.minusSeconds(600), 50);
        VenueBooking booking = booking(event, venue, oldStart, oldStart.plusSeconds(3_600));

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));
        when(venueBookingRepository.findByEventId(50L)).thenReturn(Optional.of(booking));
        when(eventRepository.save(any(Event.class))).thenAnswer(i -> i.getArgument(0));
        when(eventMapper.toDto(any(Event.class), eq(admin))).thenReturn(eventDto(50L));

        eventService.update(50L, request(10L, 20L, newStart, newStart.plusSeconds(3_600),
                newStart.minusSeconds(600), 60));

        verify(conflictService).assertVenueAvailable(
                20L, newStart, newStart.plusSeconds(3_600), 50L);
        verify(conflictService).assertClubFree(
                10L, newStart, newStart.plusSeconds(3_600), 50L);
        verify(venueBookingRepository).save(booking);
        assertThat(booking.getStartTime()).isEqualTo(newStart);
        assertThat(booking.getEndTime()).isEqualTo(newStart.plusSeconds(3_600));
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ACTIVE);
        assertThat(event.getStatus()).isEqualTo(EventStatus.PUBLISHED);
        assertThat(event.getCapacity()).isEqualTo(60);
    }

    @Test
    void updateRejectsChangingClubOfPublishedEvent() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.update(50L,
                request(11L, 20L, start, start.plusSeconds(3_600),
                        start.minusSeconds(600), 50)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("club cannot be changed");

        verify(conflictService, never()).assertVenueAvailable(any(), any(), any(), any());
    }

    @Test
    void updateRejectsCancelledEvent() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.CANCELLED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.update(50L,
                request(10L, 20L, start, start.plusSeconds(3_600),
                        start.minusSeconds(600), 50)))
                .isInstanceOf(InvalidEventStateException.class);
    }

    @Test
    void publishPropagatesVenueConflictAndDoesNotCreateBooking() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.DRAFT, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));
        doThrow(new VenueConflictException("Venue is already booked for 'Other Event'"))
                .when(conflictService).assertVenueAvailable(
                        eq(20L), eq(start), eq(start.plusSeconds(3_600)), eq(50L));

        assertThatThrownBy(() -> eventService.publish(50L))
                .isInstanceOf(VenueConflictException.class)
                .hasMessageContaining("Other Event");

        assertThat(event.getStatus()).isEqualTo(EventStatus.DRAFT);
        verify(conflictService, never()).assertClubFree(any(), any(), any(), any());
        verify(venueBookingRepository, never()).save(any(VenueBooking.class));
    }

    @Test
    void updatePropagatesClubConflictWithoutMutatingEventOrBooking() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant oldStart = Instant.now().plusSeconds(3_600);
        Instant newStart = Instant.now().plusSeconds(7_200);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, oldStart,
                oldStart.plusSeconds(3_600), oldStart.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));
        doThrow(new ClubConflictException("Club already has a published event 'Other Event'"))
                .when(conflictService).assertClubFree(
                        eq(10L), eq(newStart), eq(newStart.plusSeconds(3_600)), eq(50L));

        assertThatThrownBy(() -> eventService.update(50L,
                request(10L, 20L, newStart, newStart.plusSeconds(3_600),
                        newStart.minusSeconds(600), 50)))
                .isInstanceOf(ClubConflictException.class)
                .hasMessageContaining("Other Event");

        assertThat(event.getStartTime()).isEqualTo(oldStart);
        assertThat(event.getEndTime()).isEqualTo(oldStart.plusSeconds(3_600));
        verify(venueBookingRepository, never()).save(any(VenueBooking.class));
    }

    @Test
    void updateOfDraftEventDoesNotRunConflictChecks() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant oldStart = Instant.now().plusSeconds(3_600);
        Instant newStart = Instant.now().plusSeconds(7_200);
        Event event = event(50L, EventStatus.DRAFT, club, venue, oldStart,
                oldStart.plusSeconds(3_600), oldStart.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));
        when(eventRepository.save(any(Event.class))).thenAnswer(i -> i.getArgument(0));
        when(eventMapper.toDto(any(Event.class), eq(admin))).thenReturn(eventDto(50L));

        eventService.update(50L, request(10L, 20L, newStart, newStart.plusSeconds(3_600),
                newStart.minusSeconds(600), 50));

        assertThat(event.getStartTime()).isEqualTo(newStart);
        verify(conflictService, never()).assertVenueAvailable(any(), any(), any(), any());
        verify(conflictService, never()).assertClubFree(any(), any(), any(), any());
    }

    // ------------------------------------------------------------------ //
    //  Cancel / complete / delete                                         //
    // ------------------------------------------------------------------ //

    @Test
    void cancelPublishedEventCancelsBooking() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);
        VenueBooking booking = booking(event, venue, start, start.plusSeconds(3_600));

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));
        when(venueBookingRepository.findByEventId(50L)).thenReturn(Optional.of(booking));

        eventService.cancel(50L, "Venue unavailable");

        assertThat(event.getStatus()).isEqualTo(EventStatus.CANCELLED);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(venueBookingRepository).save(booking);
    }

    @Test
    void cancelRejectsDraftEvent() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.DRAFT, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.cancel(50L, null))
                .isInstanceOf(InvalidEventStateException.class);
    }

    @Test
    void completeRejectsEventBeforeStartTime() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.complete(50L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("before its start time");
    }

    @Test
    void completeSetsCompletedOnceStartHasPassed() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().minusSeconds(600);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));
        when(eventRepository.save(any(Event.class))).thenAnswer(i -> i.getArgument(0));
        when(eventMapper.toDto(any(Event.class), eq(admin))).thenReturn(eventDto(50L));

        eventService.complete(50L);

        assertThat(event.getStatus()).isEqualTo(EventStatus.COMPLETED);
    }

    @Test
    void deleteRemovesOnlyDraftEvents() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event draft = event(50L, EventStatus.DRAFT, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(draft));

        eventService.delete(50L);

        verify(eventRepository).delete(draft);
    }

    @Test
    void deleteRejectsPublishedEvent() {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event event = event(50L, EventStatus.PUBLISHED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(eventRepository.findById(50L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.delete(50L))
                .isInstanceOf(InvalidEventStateException.class);

        verify(eventRepository, never()).delete(any(Event.class));
    }

    // ------------------------------------------------------------------ //
    //  Visibility / listing                                               //
    // ------------------------------------------------------------------ //

    @Test
    void getHidesDraftFromStudentWithNotFound() {
        User student = user(7L, Role.STUDENT);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event draft = event(50L, EventStatus.DRAFT, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(eventRepository.findById(50L)).thenReturn(Optional.of(draft));
        when(currentUserService.getCurrentUser()).thenReturn(student);

        assertThatThrownBy(() -> eventService.get(50L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getReturnsPublishedEventToStudent() {
        User student = user(7L, Role.STUDENT);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);
        Instant start = Instant.now().plusSeconds(3_600);
        Event published = event(50L, EventStatus.PUBLISHED, club, venue, start,
                start.plusSeconds(3_600), start.minusSeconds(600), 50);

        when(eventRepository.findById(50L)).thenReturn(Optional.of(published));
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventMapper.toDto(published, student)).thenReturn(eventDto(50L));

        assertThat(eventService.get(50L).id()).isEqualTo(50L);
    }

    @Test
    void listPublicOnlyQueriesPublishedAndCompletedEvents() {
        User student = user(7L, Role.STUDENT);
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.searchPublic(
                eq(List.of(EventStatus.PUBLISHED, EventStatus.COMPLETED)),
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), any(Instant.class), any(PageRequest.class)))
                .thenReturn(Page.empty());

        PageResponse<EventDto> result = eventService.listPublic(
                null, null, null, null, null, null, false, PageRequest.of(0, 10));

        assertThat(result.content()).isEmpty();
    }

    @Test
    void listPublicAcceptsSearchAndFilterArguments() {
        User student = user(7L, Role.STUDENT);
        when(currentUserService.getCurrentUser()).thenReturn(student);
        when(eventRepository.searchPublic(
                anyList(), eq("%tech%"), eq(10L), eq(EventCategory.TECHNICAL),
                eq(20L), any(Instant.class), any(Instant.class),
                eq(true), any(Instant.class), any(PageRequest.class)))
                .thenReturn(Page.empty());

        eventService.listPublic(" Tech ", 10L, EventCategory.TECHNICAL, 20L,
                Instant.now(), Instant.now().plusSeconds(3_600), true,
                PageRequest.of(0, 10));

        verify(eventRepository).searchPublic(
                eq(List.of(EventStatus.PUBLISHED, EventStatus.COMPLETED)),
                eq("%tech%"), eq(10L), eq(EventCategory.TECHNICAL), eq(20L),
                any(Instant.class), any(Instant.class), eq(true), any(Instant.class),
                any(PageRequest.class));
    }

    // ------------------------------------------------------------------ //
    //  Helpers                                                            //
    // ------------------------------------------------------------------ //

    private void assertCreateValidationFails(EventRequest request, String expectedMessage) {
        User admin = user(1L, Role.SUPER_ADMIN);
        Club club = club(10L, true);
        Venue venue = venue(20L, true, 100);

        when(currentUserService.getCurrentUser()).thenReturn(admin);
        when(clubRepository.findById(10L)).thenReturn(Optional.of(club));
        when(venueRepository.findById(20L)).thenReturn(Optional.of(venue));

        assertThatThrownBy(() -> eventService.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining(expectedMessage);

        verify(eventRepository, never()).save(any(Event.class));
    }

    private User user(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setName("User " + id);
        user.setEmail("user" + id + "@example.com");
        user.setPasswordHash("hash");
        user.setRole(role);
        user.setActive(true);
        return user;
    }

    private Club club(Long id, boolean active) {
        Club club = new Club();
        club.setId(id);
        club.setName("Tech Club");
        club.setActive(active);
        return club;
    }

    private Venue venue(Long id, boolean active, int capacity) {
        Venue venue = new Venue();
        venue.setId(id);
        venue.setName("Main Hall");
        venue.setCapacity(capacity);
        venue.setActive(active);
        return venue;
    }

    private Event event(Long id, EventStatus status, Club club, Venue venue,
                        Instant start, Instant end, Instant deadline, int capacity) {
        Event event = new Event();
        event.setId(id);
        event.setClub(club);
        event.setVenue(venue);
        event.setTitle("Test Event");
        event.setDescription("Description");
        event.setCategory(EventCategory.TECHNICAL);
        event.setStartTime(start);
        event.setEndTime(end);
        event.setRegistrationDeadline(deadline);
        event.setCapacity(capacity);
        event.setStatus(status);
        event.setCreatedAt(start.minusSeconds(86_400));
        event.setUpdatedAt(start.minusSeconds(86_400));
        return event;
    }

    private VenueBooking booking(Event event, Venue venue, Instant start, Instant end) {
        VenueBooking booking = new VenueBooking();
        booking.setId(500L);
        booking.setEvent(event);
        booking.setVenue(venue);
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setStatus(BookingStatus.ACTIVE);
        return booking;
    }

    private EventRequest request(Long clubId, Long venueId, Instant start, Instant end,
                                 Instant deadline, int capacity) {
        return new EventRequest(clubId, "Test Event", "Description",
                EventCategory.TECHNICAL, venueId, start, end, deadline, capacity);
    }

    private EventDto eventDto(Long id) {
        Instant start = Instant.now().plusSeconds(3_600);
        return new EventDto(
                id,
                new EventDto.ClubSummary(10L, "Tech Club"),
                "Test Event",
                "Description",
                EventCategory.TECHNICAL,
                new VenueDto(20L, "Main Hall", "Block A", 100, null, true),
                start,
                start.plusSeconds(3_600),
                start.minusSeconds(600),
                50,
                0L,
                EventStatus.DRAFT,
                start.minusSeconds(86_400),
                start.minusSeconds(86_400),
                null,
                true
        );
    }
}
