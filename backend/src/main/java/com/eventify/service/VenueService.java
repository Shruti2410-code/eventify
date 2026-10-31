package com.eventify.service;

import com.eventify.dto.request.VenueRequest;
import com.eventify.dto.response.AvailabilitySlotDto;
import com.eventify.dto.response.VenueDto;
import com.eventify.entity.BookingStatus;
import com.eventify.entity.Venue;
import com.eventify.entity.VenueBooking;
import com.eventify.exception.BadRequestException;
import com.eventify.exception.NotFoundException;
import com.eventify.repository.VenueBookingRepository;
import com.eventify.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

/**
 * Venue and availability logic (PRD §8.3 — Venues).
 */
@Service
@RequiredArgsConstructor
public class VenueService {

    /** The PRD interprets availability dates in India Standard Time (PRD §8.3). */
    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");

    private final VenueRepository venueRepository;
    private final VenueBookingRepository venueBookingRepository;
    private final VenueMapper venueMapper;

    @Transactional(readOnly = true)
    public List<VenueDto> list() {
        return venueRepository.findAllByActiveTrue().stream()
                .sorted(Comparator.comparing(Venue::getName))
                .map(venueMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public VenueDto get(Long id) {
        return venueMapper.toDto(findVenue(id));
    }

    @Transactional
    public VenueDto create(VenueRequest request) {
        String name = request.name().trim();
        if (venueRepository.existsByName(name)) {
            throw new BadRequestException("A venue with this name already exists");
        }

        Venue venue = new Venue();
        venue.setName(name);
        venue.setBuilding(normalizeNullable(request.building()));
        venue.setCapacity(request.capacity());
        venue.setDescription(normalizeNullable(request.description()));
        venue.setActive(true);

        return venueMapper.toDto(venueRepository.save(venue));
    }

    @Transactional
    public VenueDto update(Long id, VenueRequest request) {
        Venue venue = findVenue(id);
        String name = request.name().trim();

        if (!venue.getName().equals(name)
                && venueRepository.existsByNameAndIdNot(name, id)) {
            throw new BadRequestException("A venue with this name already exists");
        }

        venue.setName(name);
        venue.setBuilding(normalizeNullable(request.building()));
        venue.setCapacity(request.capacity());
        venue.setDescription(normalizeNullable(request.description()));

        return venueMapper.toDto(venue);
    }

    @Transactional
    public VenueDto updateActive(Long id, boolean active) {
        Venue venue = findVenue(id);
        venue.setActive(active);
        return venueMapper.toDto(venue);
    }

    /**
     * Returns ACTIVE bookings that intersect the requested day. The day is
     * interpreted in Asia/Kolkata; returned instants are UTC.
     */
    @Transactional(readOnly = true)
    public List<AvailabilitySlotDto> availability(Long venueId, LocalDate date) {
        findVenue(venueId);

        Instant dayStart = date.atStartOfDay(KOLKATA).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(KOLKATA).toInstant();

        return venueBookingRepository.findByVenueIdAndStatusAndDay(
                        venueId, BookingStatus.ACTIVE, dayStart, dayEnd)
                .stream()
                .sorted(Comparator.comparing(VenueBooking::getStartTime))
                .map(booking -> new AvailabilitySlotDto(
                        booking.getEvent().getId(),
                        booking.getEvent().getTitle(),
                        booking.getStartTime(),
                        booking.getEndTime()))
                .toList();
    }

    private Venue findVenue(Long id) {
        return venueRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Venue not found: " + id));
    }

    private String normalizeNullable(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
