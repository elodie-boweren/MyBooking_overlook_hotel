package com.MyBooking.employee.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow shift creation DTO referencing dedicated
 * {@code employeePublicId} ({@code Employee.publicId}).
 */
public class ShiftCreateRequestDto {

    @NotNull(message = "Employee public ID is required")
    private UUID employeePublicId;

    @NotNull(message = "Start time is required")
    private LocalDateTime startAt;

    @NotNull(message = "End time is required")
    private LocalDateTime endAt;

    public ShiftCreateRequestDto() {}

    public ShiftCreateRequestDto(UUID employeePublicId, LocalDateTime startAt, LocalDateTime endAt) {
        this.employeePublicId = employeePublicId;
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }

    public LocalDateTime getEndAt() { return endAt; }
    public void setEndAt(LocalDateTime endAt) { this.endAt = endAt; }
}
