package com.eventify.service;

import com.eventify.entity.Event;
import com.eventify.entity.EventStatus;
import com.eventify.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Automatically completes PUBLISHED events whose end_time has passed
 * (PRD §5.1, §6.1). Cron comes from {@code eventify.scheduler.auto-complete-cron}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EventAutoCompleteScheduler {

    private final EventRepository eventRepository;

    @Scheduled(cron = "#{@eventifyProperties.scheduler.autoCompleteCron}")
    @Transactional
    public void completePastEvents() {
        List<Event> events = eventRepository.findAllByStatusAndEndTimeBefore(
                EventStatus.PUBLISHED, Instant.now());

        if (events.isEmpty()) {
            return;
        }

        events.forEach(event -> event.setStatus(EventStatus.COMPLETED));
        eventRepository.saveAll(events);
        log.info("Auto-completed {} event(s) whose end time has passed", events.size());
    }
}
