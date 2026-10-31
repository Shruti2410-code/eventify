package com.eventify.service;

import com.eventify.dto.response.ClubDto;
import com.eventify.entity.Club;
import org.springframework.stereotype.Component;

/**
 * Maps {@link Club} entities to {@link ClubDto} responses (PRD §8.4).
 */
@Component
public class ClubMapper {

    public ClubDto toDto(Club club) {
        return new ClubDto(
                club.getId(),
                club.getName(),
                club.getDescription(),
                club.isActive()
        );
    }
}
