package com.MyBooking.employee.dto;

import com.MyBooking.employee.domain.Department;
import com.MyBooking.employee.domain.EmployeeStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021 / 19th Tier A Entity):
 * Narrow employee response DTO exposing distinct {@code employeePublicId}
 * ({@code Employee.publicId}) and {@code userPublicId} ({@code User.publicId})
 * ahead of Phase 4 {@code work}/{@code auth} schema split (zero internal {@code BIGINT} IDs).
 */
public class EmployeeResponseDto {

    private UUID employeePublicId;
    private UUID userPublicId;
    private String email;
    private String firstName;
    private String lastName;
    private EmployeeStatus status;
    private String jobTitle;
    private Department department;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public EmployeeResponseDto() {}

    public EmployeeResponseDto(
            UUID employeePublicId,
            UUID userPublicId,
            String email,
            String firstName,
            String lastName,
            EmployeeStatus status,
            String jobTitle,
            Department department,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.employeePublicId = employeePublicId;
        this.userPublicId = userPublicId;
        this.email = email;
        this.firstName = firstName;
        this.lastName = lastName;
        this.status = status;
        this.jobTitle = jobTitle;
        this.department = department;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public EmployeeStatus getStatus() { return status; }
    public void setStatus(EmployeeStatus status) { this.status = status; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }

    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
