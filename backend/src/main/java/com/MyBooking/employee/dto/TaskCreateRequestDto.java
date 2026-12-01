package com.MyBooking.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow admin task creation DTO referencing dedicated
 * {@code employeePublicId} ({@code Employee.publicId}).
 */
public class TaskCreateRequestDto {

    @NotNull(message = "Employee public ID is required")
    private UUID employeePublicId;

    @NotBlank(message = "Title is required")
    @Size(max = 100, message = "Title must not exceed 100 characters")
    private String title;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    public TaskCreateRequestDto() {}

    public TaskCreateRequestDto(UUID employeePublicId, String title, String description) {
        this.employeePublicId = employeePublicId;
        this.title = title;
        this.description = description;
    }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
