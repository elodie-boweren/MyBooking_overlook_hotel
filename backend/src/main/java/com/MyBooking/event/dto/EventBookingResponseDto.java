package com.MyBooking.event.dto;

import com.MyBooking.event.domain.EventBookingStatus;
import com.MyBooking.event.domain.EventType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow event booking response DTO exposing RFC 9562 UUIDv7 identifiers only
 * ({@code publicId}, {@code eventPublicId}, {@code clientPublicId}, optional {@code reservationPublicId}).
 */
public class EventBookingResponseDto {

    private UUID publicId;
    private UUID eventPublicId;
    private String eventName;
    private EventType eventType;
    private LocalDateTime eventStartAt;
    private LocalDateTime eventEndAt;
    private BigDecimal eventPrice;
    private String eventCurrency;
    private UUID clientPublicId;
    private String userFirstName;
    private String userLastName;
    private String userEmail;
    private UUID reservationPublicId;
    private EventBookingStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public EventBookingResponseDto() {}

    public EventBookingResponseDto(
            UUID publicId,
            UUID eventPublicId,
            String eventName,
            EventType eventType,
            LocalDateTime eventStartAt,
            LocalDateTime eventEndAt,
            BigDecimal eventPrice,
            String eventCurrency,
            UUID clientPublicId,
            String userFirstName,
            String userLastName,
            String userEmail,
            UUID reservationPublicId,
            EventBookingStatus status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.publicId = publicId;
        this.eventPublicId = eventPublicId;
        this.eventName = eventName;
        this.eventType = eventType;
        this.eventStartAt = eventStartAt;
        this.eventEndAt = eventEndAt;
        this.eventPrice = eventPrice;
        this.eventCurrency = eventCurrency;
        this.clientPublicId = clientPublicId;
        this.userFirstName = userFirstName;
        this.userLastName = userLastName;
        this.userEmail = userEmail;
        this.reservationPublicId = reservationPublicId;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getEventPublicId() { return eventPublicId; }
    public void setEventPublicId(UUID eventPublicId) { this.eventPublicId = eventPublicId; }

    public String getEventName() { return eventName; }
    public void setEventName(String eventName) { this.eventName = eventName; }

    public EventType getEventType() { return eventType; }
    public void setEventType(EventType eventType) { this.eventType = eventType; }

    public LocalDateTime getEventStartAt() { return eventStartAt; }
    public void setEventStartAt(LocalDateTime eventStartAt) { this.eventStartAt = eventStartAt; }

    public LocalDateTime getEventEndAt() { return eventEndAt; }
    public void setEventEndAt(LocalDateTime eventEndAt) { this.eventEndAt = eventEndAt; }

    public BigDecimal getEventPrice() { return eventPrice; }
    public void setEventPrice(BigDecimal eventPrice) { this.eventPrice = eventPrice; }

    public String getEventCurrency() { return eventCurrency; }
    public void setEventCurrency(String eventCurrency) { this.eventCurrency = eventCurrency; }

    public UUID getClientPublicId() { return clientPublicId; }
    public void setClientPublicId(UUID clientPublicId) { this.clientPublicId = clientPublicId; }

    public String getUserFirstName() { return userFirstName; }
    public void setUserFirstName(String userFirstName) { this.userFirstName = userFirstName; }

    public String getUserLastName() { return userLastName; }
    public void setUserLastName(String userLastName) { this.userLastName = userLastName; }

    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public UUID getReservationPublicId() { return reservationPublicId; }
    public void setReservationPublicId(UUID reservationPublicId) { this.reservationPublicId = reservationPublicId; }

    public EventBookingStatus getStatus() { return status; }
    public void setStatus(EventBookingStatus status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
