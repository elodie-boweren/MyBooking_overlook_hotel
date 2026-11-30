package com.MyBooking.reservation.dto;

import com.MyBooking.reservation.domain.ReservationStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021):
 * Narrow reservation response DTO exposing RFC 9562 UUIDv7 identifiers only
 * ({@code publicId}, {@code clientPublicId}, {@code roomPublicId}) with zero internal {@code BIGINT} IDs.
 */
public class ReservationResponseDto {

    private UUID publicId;
    private LocalDate checkIn;
    private LocalDate checkOut;
    private Integer numberOfGuests;
    private BigDecimal totalPrice;
    private String currency;
    private ReservationStatus status;
    private UUID clientPublicId;
    private String clientName;
    private String clientEmail;
    private UUID roomPublicId;
    private String roomNumber;
    private String roomType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ReservationResponseDto() {}

    public ReservationResponseDto(
            UUID publicId,
            LocalDate checkIn,
            LocalDate checkOut,
            Integer numberOfGuests,
            BigDecimal totalPrice,
            String currency,
            ReservationStatus status,
            UUID clientPublicId,
            String clientName,
            String clientEmail,
            UUID roomPublicId,
            String roomNumber,
            String roomType,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.publicId = publicId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.numberOfGuests = numberOfGuests;
        this.totalPrice = totalPrice;
        this.currency = currency;
        this.status = status;
        this.clientPublicId = clientPublicId;
        this.clientName = clientName;
        this.clientEmail = clientEmail;
        this.roomPublicId = roomPublicId;
        this.roomNumber = roomNumber;
        this.roomType = roomType;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public LocalDate getCheckIn() { return checkIn; }
    public void setCheckIn(LocalDate checkIn) { this.checkIn = checkIn; }

    public LocalDate getCheckOut() { return checkOut; }
    public void setCheckOut(LocalDate checkOut) { this.checkOut = checkOut; }

    public Integer getNumberOfGuests() { return numberOfGuests; }
    public void setNumberOfGuests(Integer numberOfGuests) { this.numberOfGuests = numberOfGuests; }

    public BigDecimal getTotalPrice() { return totalPrice; }
    public void setTotalPrice(BigDecimal totalPrice) { this.totalPrice = totalPrice; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public ReservationStatus getStatus() { return status; }
    public void setStatus(ReservationStatus status) { this.status = status; }

    public UUID getClientPublicId() { return clientPublicId; }
    public void setClientPublicId(UUID clientPublicId) { this.clientPublicId = clientPublicId; }

    public String getClientName() { return clientName; }
    public void setClientName(String clientName) { this.clientName = clientName; }

    public String getClientEmail() { return clientEmail; }
    public void setClientEmail(String clientEmail) { this.clientEmail = clientEmail; }

    public UUID getRoomPublicId() { return roomPublicId; }
    public void setRoomPublicId(UUID roomPublicId) { this.roomPublicId = roomPublicId; }

    public String getRoomNumber() { return roomNumber; }
    public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber; }

    public String getRoomType() { return roomType; }
    public void setRoomType(String roomType) { this.roomType = roomType; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
