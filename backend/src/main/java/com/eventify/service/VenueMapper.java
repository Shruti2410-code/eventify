package com.eventify.service;

import com.eventify.dto.response.VenueDto;
import com.eventify.entity.Venue;
import org.springframework.stereotype.Component;

/**
 * Maps {@link Venue} entities to {@link VenueDto} responses (PRD §8.4).
 */
@Component
public class VenueMapper {

    public VenueDto toDto(Venue venue) {
        return new VenueDto(
                venue.getId(),
                venue.getName(),
                venue.getBuilding(),
                venue.getCapacity(),
                venue.getDescription(),
                venue.isActive()
        );
    }
}
