package com.eventify.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Placeholder implementation of the developer-owned {@link ConflictService}
 * (PRD §7.1). No conflict detection is performed yet.
 */
@Service
@Slf4j
public class ConflictServiceImpl implements ConflictService {

    @PostConstruct
    void logPlaceholderActive() {
        log.warn("ConflictService placeholder is active: venue and club conflict detection "
                + "are NOT enforced until the developer implements PRD §7.1.");
    }

    @Override
    public void assertVenueAvailable(Long venueId, Instant start, Instant end, Long excludeEventId) {
        // TODO(DEV): implement per PRD §7.1
    }

    @Override
    public void assertClubFree(Long clubId, Instant start, Instant end, Long excludeEventId) {
        // TODO(DEV): implement per PRD §7.1
    }
}
