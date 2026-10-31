package com.eventify.service;

import com.eventify.dto.response.AvailabilitySlotDto;
import com.eventify.entity.BookingStatus;
import com.eventify.entity.Event;
import com.eventify.entity.Venue;
import com.eventify.entity.VenueBooking;
import com.eventify.repository.VenueBookingRepository;
import com.eventify.repository.VenueRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests for venue availability (PRD §8.3).
 */
@ExtendWith(MockitoExtension.class)
class VenueServiceTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");

    @Mock
    private VenueRepository venueRepository;
    @Mock
    private VenueBookingRepository venueBookingRepository;
    @Mock
    private VenueMapper venueMapper;

    @InjectMocks
    private VenueService venueService;

    @Test
    void availabilityInterpretsDateInAsiaKolkataAndReturnsActiveBookings() {
        Long venueId = 20L;
        LocalDate date = LocalDate.of(2026, 10, 19);
        Instant dayStart = date.atStartOfDay(KOLKATA).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(KOLKATA).toInstant();

        Venue venue = new Venue();
        venue.setId(venueId);
        venue.setName("Main Hall");
        venue.setCapacity(100);
        venue.setActive(true);

        Event event = new Event();
        event.setId(100L);
        event.setTitle("Tech Talk");

        VenueBooking booking = new VenueBooking();
        booking.setId(500L);
        booking.setEvent(event);
        booking.setVenue(venue);
        booking.setStartTime(Instant.parse("2026-10-19T04:00:00Z"));
        booking.setEndTime(Instant.parse("2026-10-19T06:00:00Z"));
        booking.setStatus(BookingStatus.ACTIVE);

        when(venueRepository.findById(venueId)).thenReturn(Optional.of(venue));
        when(venueBookingRepository.findByVenueIdAndStatusAndDay(
                venueId, BookingStatus.ACTIVE, dayStart, dayEnd))
                .thenReturn(List.of(booking));

        List<AvailabilitySlotDto> slots = venueService.availability(venueId, date);

        assertThat(slots).hasSize(1);
        assertThat(slots.get(0).eventId()).isEqualTo(100L);
        assertThat(slots.get(0).title()).isEqualTo("Tech Talk");
        assertThat(slots.get(0).startTime()).isEqualTo(Instant.parse("2026-10-19T04:00:00Z"));
        assertThat(slots.get(0).endTime()).isEqualTo(Instant.parse("2026-10-19T06:00:00Z"));

        // 2026-10-19 00:00 in IST is 2026-10-18 18:30 UTC.
        verify(venueBookingRepository).findByVenueIdAndStatusAndDay(
                venueId, BookingStatus.ACTIVE,
                Instant.parse("2026-10-18T18:30:00Z"),
                Instant.parse("2026-10-19T18:30:00Z"));
    }
}
