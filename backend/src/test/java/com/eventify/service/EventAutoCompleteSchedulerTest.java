package com.eventify.service;

import com.eventify.entity.Club;
import com.eventify.entity.Event;
import com.eventify.entity.EventCategory;
import com.eventify.entity.EventStatus;
import com.eventify.entity.Venue;
import com.eventify.repository.EventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pure Mockito unit tests for the auto-complete scheduler (PRD §6.1).
 */
@ExtendWith(MockitoExtension.class)
class EventAutoCompleteSchedulerTest {

    @Mock
    private EventRepository eventRepository;

    @InjectMocks
    private EventAutoCompleteScheduler scheduler;

    @Test
    void completePastEventsMarksPublishedEventsAsCompleted() {
        Event first = event(1L);
        Event second = event(2L);
        when(eventRepository.findAllByStatusAndEndTimeBefore(
                org.mockito.ArgumentMatchers.eq(EventStatus.PUBLISHED), any(Instant.class)))
                .thenReturn(List.of(first, second));

        scheduler.completePastEvents();

        assertThat(first.getStatus()).isEqualTo(EventStatus.COMPLETED);
        assertThat(second.getStatus()).isEqualTo(EventStatus.COMPLETED);
        verify(eventRepository).saveAll(List.of(first, second));
    }

    @Test
    void completePastEventsDoesNothingWhenNoEventsHaveEnded() {
        when(eventRepository.findAllByStatusAndEndTimeBefore(
                org.mockito.ArgumentMatchers.eq(EventStatus.PUBLISHED), any(Instant.class)))
                .thenReturn(List.of());

        scheduler.completePastEvents();

        verify(eventRepository, never()).saveAll(any());
    }

    private Event event(Long id) {
        Club club = new Club();
        club.setId(10L);
        club.setName("Tech Club");
        club.setActive(true);

        Venue venue = new Venue();
        venue.setId(20L);
        venue.setName("Main Hall");
        venue.setCapacity(100);
        venue.setActive(true);

        Instant start = Instant.now().minusSeconds(7_200);
        Event event = new Event();
        event.setId(id);
        event.setClub(club);
        event.setVenue(venue);
        event.setTitle("Past Event " + id);
        event.setCategory(EventCategory.TECHNICAL);
        event.setStartTime(start);
        event.setEndTime(start.plusSeconds(3_600));
        event.setRegistrationDeadline(start.minusSeconds(600));
        event.setCapacity(50);
        event.setStatus(EventStatus.PUBLISHED);
        return event;
    }
}
