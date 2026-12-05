package com.MyBooking.employee.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow training assignment DTO referencing dedicated
 * {@code employeePublicId} ({@code Employee.publicId}) and {@code trainingPublicId}.
 */
public class EmployeeTrainingCreateRequestDto {

    @NotNull(message = "Employee public ID is required")
    private UUID employeePublicId;

    @NotNull(message = "Training public ID is required")
    private UUID trainingPublicId;

    public EmployeeTrainingCreateRequestDto() {}

    public EmployeeTrainingCreateRequestDto(UUID employeePublicId, UUID trainingPublicId) {
        this.employeePublicId = employeePublicId;
        this.trainingPublicId = trainingPublicId;
    }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public UUID getTrainingPublicId() { return trainingPublicId; }
    public void setTrainingPublicId(UUID trainingPublicId) { this.trainingPublicId = trainingPublicId; }
}
