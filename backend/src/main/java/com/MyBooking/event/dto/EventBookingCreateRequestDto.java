package com.MyBooking.event.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021 / OWASP API3:2023): Narrow event booking creation DTO
 * referencing {@code eventPublicId} and optional {@code reservationPublicId}.
 */
public class EventBookingCreateRequestDto {

    @NotNull(message = "Event public ID is required")
    private UUID eventPublicId;

    private UUID reservationPublicId;

    @Min(value = 1, message = "Number of participants must be at least 1")
    private Integer numberOfParticipants = 1;

    private String specialRequests;

    public EventBookingCreateRequestDto() {}

    public EventBookingCreateRequestDto(UUID eventPublicId, UUID reservationPublicId) {
        this.eventPublicId = eventPublicId;
        this.reservationPublicId = reservationPublicId;
    }

    public EventBookingCreateRequestDto(
            UUID eventPublicId,
            UUID reservationPublicId,
            Integer numberOfParticipants,
            String specialRequests
    ) {
        this.eventPublicId = eventPublicId;
        this.reservationPublicId = reservationPublicId;
        this.numberOfParticipants = numberOfParticipants;
        this.specialRequests = specialRequests;
    }

    public UUID getEventPublicId() { return eventPublicId; }
    public void setEventPublicId(UUID eventPublicId) { this.eventPublicId = eventPublicId; }

    public UUID getReservationPublicId() { return reservationPublicId; }
    public void setReservationPublicId(UUID reservationPublicId) { this.reservationPublicId = reservationPublicId; }

    public Integer getNumberOfParticipants() { return numberOfParticipants; }
    public void setNumberOfParticipants(Integer numberOfParticipants) { this.numberOfParticipants = numberOfParticipants; }

    public String getSpecialRequests() { return specialRequests; }
    public void setSpecialRequests(String specialRequests) { this.specialRequests = specialRequests; }
}
