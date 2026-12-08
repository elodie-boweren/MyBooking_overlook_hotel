package com.MyBooking.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021 / OWASP API3:2023): Narrow admin employee creation DTO
 * referencing target user by UUIDv7 {@code userPublicId}.
 */
public class EmployeeCreateRequestDto {

    @NotNull(message = "User public ID is required")
    private UUID userPublicId;

    @NotBlank(message = "Job title is required")
    @Size(max = 100, message = "Job title must not exceed 100 characters")
    private String jobTitle;

    public EmployeeCreateRequestDto() {}

    public EmployeeCreateRequestDto(UUID userPublicId, String jobTitle) {
        this.userPublicId = userPublicId;
        this.jobTitle = jobTitle;
    }

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
}
