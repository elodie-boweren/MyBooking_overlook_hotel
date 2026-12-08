package com.MyBooking.room.dto;

import com.MyBooking.room.domain.Room;
import com.MyBooking.room.domain.RoomStatus;
import com.MyBooking.room.domain.RoomType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / Discrepancy D-05):
 * Narrow room response DTO exposing RFC 9562 UUIDv7 {@code publicId} only.
 * Internal {@code BIGINT id} and optimistic-locking {@code version} are excluded.
 */
public class RoomResponseDto {

    private UUID publicId;
    private String number;
    private RoomType roomType;
    private Integer capacity;
    private BigDecimal price;
    private String currency;
    private RoomStatus status;
    private String description;
    private String equipment;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public RoomResponseDto() {}

    public RoomResponseDto(
            UUID publicId,
            String number,
            RoomType roomType,
            Integer capacity,
            BigDecimal price,
            String currency,
            RoomStatus status,
            String description,
            String equipment,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.publicId = publicId;
        this.number = number;
        this.roomType = roomType;
        this.capacity = capacity;
        this.price = price;
        this.currency = currency;
        this.status = status;
        this.description = description;
        this.equipment = equipment;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static RoomResponseDto from(Room room) {
        return new RoomResponseDto(
            room.getPublicId(),
            room.getNumber(),
            room.getRoomType(),
            room.getCapacity(),
            room.getPrice(),
            room.getCurrency(),
            room.getStatus(),
            room.getDescription(),
            room.getEquipment(),
            room.getCreatedAt(),
            room.getUpdatedAt()
        );
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }

    public RoomType getRoomType() { return roomType; }
    public void setRoomType(RoomType roomType) { this.roomType = roomType; }

    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public RoomStatus getStatus() { return status; }
    public void setStatus(RoomStatus status) { this.status = status; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getEquipment() { return equipment; }
    public void setEquipment(String equipment) { this.equipment = equipment; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
