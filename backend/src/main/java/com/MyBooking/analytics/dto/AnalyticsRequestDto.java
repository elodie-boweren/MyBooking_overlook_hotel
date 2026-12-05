package com.MyBooking.analytics.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Analytics request filter DTO using RFC 9562 UUIDv7 resource filters
 * ({@code employeePublicId}, {@code roomPublicId}, {@code installationPublicId}).
 */
public class AnalyticsRequestDto {

    @NotNull(message = "Start date is required")
    private LocalDate startDate;

    @NotNull(message = "End date is required")
    private LocalDate endDate;

    private Integer months;
    private UUID employeePublicId;
    private UUID roomPublicId;
    private UUID installationPublicId;

    public AnalyticsRequestDto() {}

    public AnalyticsRequestDto(LocalDate startDate, LocalDate endDate) {
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public AnalyticsRequestDto(LocalDate startDate, LocalDate endDate, Integer months) {
        this.startDate = startDate;
        this.endDate = endDate;
        this.months = months;
    }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public Integer getMonths() { return months; }
    public void setMonths(Integer months) { this.months = months; }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public UUID getRoomPublicId() { return roomPublicId; }
    public void setRoomPublicId(UUID roomPublicId) { this.roomPublicId = roomPublicId; }

    public UUID getInstallationPublicId() { return installationPublicId; }
    public void setInstallationPublicId(UUID installationPublicId) { this.installationPublicId = installationPublicId; }
}
