package com.eventify.service;

import com.eventify.dto.response.RegistrationDto;
import com.eventify.entity.Registration;
import org.springframework.stereotype.Component;

/**
 * Maps {@link Registration} entities to {@link RegistrationDto} responses (PRD §8.4).
 */
@Component
public class RegistrationMapper {

    public RegistrationDto toDto(Registration registration) {
        RegistrationDto.EventSummary event = new RegistrationDto.EventSummary(
                registration.getEvent().getId(),
                registration.getEvent().getTitle(),
                registration.getEvent().getStartTime(),
                registration.getEvent().getEndTime(),
                registration.getEvent().getStatus()
        );

        RegistrationDto.UserSummary user = new RegistrationDto.UserSummary(
                registration.getUser().getId(),
                registration.getUser().getName(),
                registration.getUser().getRollNumber(),
                registration.getUser().getDepartment(),
                registration.getUser().getYearOfStudy() == null
                        ? null
                        : registration.getUser().getYearOfStudy().intValue()
        );

        return new RegistrationDto(
                registration.getId(),
                event,
                user,
                registration.getStatus(),
                registration.getRegisteredAt()
        );
    }
}
