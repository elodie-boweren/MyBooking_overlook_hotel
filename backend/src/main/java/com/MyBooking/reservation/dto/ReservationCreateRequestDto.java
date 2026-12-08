package com.MyBooking.reservation.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / OWASP API3:2023):
 * Narrow DTO for creating a new reservation using RFC 9562 UUIDv7 {@code roomPublicId}.
 * Excludes all server-owned fields ({@code id}, {@code publicId}, {@code clientId},
 * {@code clientPublicId}, {@code totalPrice}, {@code status}).
 */
public class ReservationCreateRequestDto {

    @NotNull(message = "Room public ID is required")
    private UUID roomPublicId;

    @NotNull(message = "Check-in date is required")
    @Future(message = "Check-in date must be in the future")
    private LocalDate checkIn;

    @NotNull(message = "Check-out date is required")
    @Future(message = "Check-out date must be in the future")
    private LocalDate checkOut;

    @NotNull(message = "Number of guests is required")
    @Min(value = 1, message = "Number of guests must be at least 1")
    @Max(value = 10, message = "Number of guests must not exceed 10")
    private Integer numberOfGuests;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 3, message = "Currency must be exactly 3 characters")
    private String currency;

    @Min(value = 0, message = "Points used must be non-negative")
    private Integer pointsUsed = 0;

    public ReservationCreateRequestDto() {}

    public ReservationCreateRequestDto(
            UUID roomPublicId,
            LocalDate checkIn,
            LocalDate checkOut,
            Integer numberOfGuests,
            String currency
    ) {
        this.roomPublicId = roomPublicId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.numberOfGuests = numberOfGuests;
        this.currency = currency;
    }

    public UUID getRoomPublicId() { return roomPublicId; }
    public void setRoomPublicId(UUID roomPublicId) { this.roomPublicId = roomPublicId; }

    public LocalDate getCheckIn() { return checkIn; }
    public void setCheckIn(LocalDate checkIn) { this.checkIn = checkIn; }

    public LocalDate getCheckOut() { return checkOut; }
    public void setCheckOut(LocalDate checkOut) { this.checkOut = checkOut; }

    public Integer getNumberOfGuests() { return numberOfGuests; }
    public void setNumberOfGuests(Integer numberOfGuests) { this.numberOfGuests = numberOfGuests; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public Integer getPointsUsed() { return pointsUsed; }
    public void setPointsUsed(Integer pointsUsed) { this.pointsUsed = pointsUsed; }

    @Override
    public String toString() {
        return "ReservationCreateRequestDto{" +
                "roomPublicId=" + roomPublicId +
                ", checkIn=" + checkIn +
                ", checkOut=" + checkOut +
                ", numberOfGuests=" + numberOfGuests +
                ", currency='" + currency + '\'' +
                ", pointsUsed=" + pointsUsed +
                '}';
    }
}
