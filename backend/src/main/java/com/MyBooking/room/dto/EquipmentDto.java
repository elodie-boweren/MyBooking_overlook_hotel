package com.MyBooking.room.dto;

import com.MyBooking.room.domain.Equipment;
import com.MyBooking.room.domain.EquipmentType;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021): Narrow Equipment DTO exposing UUIDv7 {@code publicId}.
 */
public class EquipmentDto {

    private UUID publicId;
    private String name;
    private String description;
    private EquipmentType equipmentType;
    private Integer quantity;
    private Integer availableQuantity;
    private String brand;
    private String model;
    private Boolean isActive;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public EquipmentDto() {}

    public static EquipmentDto from(Equipment equipment) {
        EquipmentDto dto = new EquipmentDto();
        dto.setPublicId(equipment.getPublicId());
        dto.setName(equipment.getName());
        dto.setDescription(equipment.getDescription());
        dto.setEquipmentType(equipment.getEquipmentType());
        dto.setQuantity(equipment.getQuantity());
        dto.setAvailableQuantity(equipment.getAvailableQuantity());
        dto.setBrand(equipment.getBrand());
        dto.setModel(equipment.getModel());
        dto.setIsActive(equipment.getIsActive());
        dto.setCreatedAt(equipment.getCreatedAt());
        dto.setUpdatedAt(equipment.getUpdatedAt());
        return dto;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public EquipmentType getEquipmentType() { return equipmentType; }
    public void setEquipmentType(EquipmentType equipmentType) { this.equipmentType = equipmentType; }

    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }

    public Integer getAvailableQuantity() { return availableQuantity; }
    public void setAvailableQuantity(Integer availableQuantity) { this.availableQuantity = availableQuantity; }

    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
