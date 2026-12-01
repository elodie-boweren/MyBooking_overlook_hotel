package com.MyBooking.employee.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow shift response DTO exposing RFC 9562 UUIDv7 identifiers only
 * ({@code publicId}, {@code employeePublicId}).
 */
public class ShiftResponseDto {

    private UUID publicId;
    private UUID employeePublicId;
    private String employeeName;
    private String employeeEmail;
    private LocalDateTime startAt;
    private LocalDateTime endAt;

    public ShiftResponseDto() {}

    public ShiftResponseDto(
            UUID publicId,
            UUID employeePublicId,
            String employeeName,
            String employeeEmail,
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        this.publicId = publicId;
        this.employeePublicId = employeePublicId;
        this.employeeName = employeeName;
        this.employeeEmail = employeeEmail;
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

    public String getEmployeeEmail() { return employeeEmail; }
    public void setEmployeeEmail(String employeeEmail) { this.employeeEmail = employeeEmail; }

    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }

    public LocalDateTime getEndAt() { return endAt; }
    public void setEndAt(LocalDateTime endAt) { this.endAt = endAt; }
}
