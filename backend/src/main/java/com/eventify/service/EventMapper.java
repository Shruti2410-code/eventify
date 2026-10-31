package com.eventify.service;

import com.eventify.dto.response.EventDto;
import com.eventify.dto.response.VenueDto;
import com.eventify.entity.Event;
import com.eventify.entity.Registration;
import com.eventify.entity.RegistrationStatus;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.repository.RegistrationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Maps {@link Event} entities to {@link EventDto} responses (PRD §8.4).
 */
@Component
@RequiredArgsConstructor
public class EventMapper {

    private final RegistrationRepository registrationRepository;
    private final VenueMapper venueMapper;

    public EventDto toDto(Event event, User currentUser) {
        long registeredCount = registrationRepository.countByEventIdAndStatus(
                event.getId(), RegistrationStatus.REGISTERED);

        RegistrationStatus myRegistrationStatus = null;
        if (currentUser != null && currentUser.getRole() == Role.STUDENT) {
            myRegistrationStatus = registrationRepository
                    .findByEventIdAndUserId(event.getId(), currentUser.getId())
                    .map(Registration::getStatus)
                    .orElse(null);
        }

        Instant now = Instant.now();
        boolean registrationOpen = event.getStatus() == com.eventify.entity.EventStatus.PUBLISHED
                && now.isBefore(event.getRegistrationDeadline())
                && now.isBefore(event.getStartTime())
                && registeredCount < event.getCapacity();

        VenueDto venue = venueMapper.toDto(event.getVenue());
        EventDto.ClubSummary club = new EventDto.ClubSummary(
                event.getClub().getId(), event.getClub().getName());

        return new EventDto(
                event.getId(),
                club,
                event.getTitle(),
                event.getDescription(),
                event.getCategory(),
                venue,
                event.getStartTime(),
                event.getEndTime(),
                event.getRegistrationDeadline(),
                event.getCapacity(),
                registeredCount,
                event.getStatus(),
                event.getCreatedAt(),
                event.getUpdatedAt(),
                myRegistrationStatus,
                registrationOpen
        );
    }
}
