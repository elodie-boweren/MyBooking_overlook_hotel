package com.MyBooking.employee.dto;

import com.MyBooking.employee.domain.LeaveRequestStatus;
import java.time.LocalDate;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow leave request response DTO exposing RFC 9562 UUIDv7 identifiers only
 * ({@code publicId}, {@code employeePublicId}).
 */
public class LeaveRequestResponseDto {

    private UUID publicId;
    private UUID employeePublicId;
    private String employeeName;
    private String employeeEmail;
    private LocalDate fromDate;
    private LocalDate toDate;
    private LeaveRequestStatus status;
    private String reason;

    public LeaveRequestResponseDto() {}

    public LeaveRequestResponseDto(
            UUID publicId,
            UUID employeePublicId,
            String employeeName,
            String employeeEmail,
            LocalDate fromDate,
            LocalDate toDate,
            LeaveRequestStatus status,
            String reason
    ) {
        this.publicId = publicId;
        this.employeePublicId = employeePublicId;
        this.employeeName = employeeName;
        this.employeeEmail = employeeEmail;
        this.fromDate = fromDate;
        this.toDate = toDate;
        this.status = status;
        this.reason = reason;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

    public String getEmployeeEmail() { return employeeEmail; }
    public void setEmployeeEmail(String employeeEmail) { this.employeeEmail = employeeEmail; }

    public LocalDate getFromDate() { return fromDate; }
    public void setFromDate(LocalDate fromDate) { this.fromDate = fromDate; }

    public LocalDate getToDate() { return toDate; }
    public void setToDate(LocalDate toDate) { this.toDate = toDate; }

    public LeaveRequestStatus getStatus() { return status; }
    public void setStatus(LeaveRequestStatus status) { this.status = status; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
