package com.MyBooking.installation.dto;

import com.MyBooking.installation.domain.Installation;
import com.MyBooking.installation.domain.InstallationType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021):
 * Narrow installation response DTO exposing RFC 9562 UUIDv7 {@code publicId} only
 * (zero internal {@code BIGINT id}).
 */
public class InstallationResponseDto {

    private UUID publicId;
    private String name;
    private String description;
    private InstallationType installationType;
    private Integer capacity;
    private BigDecimal hourlyRate;
    private String currency;
    private String equipment;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public InstallationResponseDto() {}

    public InstallationResponseDto(
            UUID publicId,
            String name,
            String description,
            InstallationType installationType,
            Integer capacity,
            BigDecimal hourlyRate,
            String currency,
            String equipment,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.publicId = publicId;
        this.name = name;
        this.description = description;
        this.installationType = installationType;
        this.capacity = capacity;
        this.hourlyRate = hourlyRate;
        this.currency = currency;
        this.equipment = equipment;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static InstallationResponseDto from(Installation installation) {
        return new InstallationResponseDto(
            installation.getPublicId(),
            installation.getName(),
            installation.getDescription(),
            installation.getInstallationType(),
            installation.getCapacity(),
            installation.getHourlyRate(),
            installation.getCurrency(),
            installation.getEquipment(),
            installation.getCreatedAt(),
            installation.getUpdatedAt()
        );
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public InstallationType getInstallationType() { return installationType; }
    public void setInstallationType(InstallationType installationType) { this.installationType = installationType; }

    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }

    public BigDecimal getHourlyRate() { return hourlyRate; }
    public void setHourlyRate(BigDecimal hourlyRate) { this.hourlyRate = hourlyRate; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public String getEquipment() { return equipment; }
    public void setEquipment(String equipment) { this.equipment = equipment; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
