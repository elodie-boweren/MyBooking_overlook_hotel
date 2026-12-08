package com.MyBooking.employee.dto;

import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow employee availability DTO exposing dedicated
 * {@code employeePublicId} ({@code Employee.publicId}).
 */
public class EmployeeAvailabilityDto {

    private UUID employeePublicId;
    private String employeeName;
    private boolean available;
    private String reason;

    public EmployeeAvailabilityDto() {}

    public EmployeeAvailabilityDto(UUID employeePublicId, String employeeName, boolean available, String reason) {
        this.employeePublicId = employeePublicId;
        this.employeeName = employeeName;
        this.available = available;
        this.reason = reason;
    }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
