package com.MyBooking.employee.dto;

import com.MyBooking.employee.domain.TrainingStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow composite Tier B {@code EmployeeTraining} response DTO
 * exposing {@code (employeePublicId, trainingPublicId)} with zero internal {@code BIGINT} IDs.
 */
public class EmployeeTrainingResponseDto {

    private UUID employeePublicId;
    private String employeeName;
    private String employeeEmail;
    private UUID trainingPublicId;
    private String trainingTitle;
    private LocalDate startDate;
    private LocalDate endDate;
    private TrainingStatus status;
    private LocalDateTime assignedAt;
    private LocalDateTime completedAt;

    public EmployeeTrainingResponseDto() {}

    public EmployeeTrainingResponseDto(
            UUID employeePublicId,
            String employeeName,
            String employeeEmail,
            UUID trainingPublicId,
            String trainingTitle,
            LocalDate startDate,
            LocalDate endDate,
            TrainingStatus status,
            LocalDateTime assignedAt,
            LocalDateTime completedAt
    ) {
        this.employeePublicId = employeePublicId;
        this.employeeName = employeeName;
        this.employeeEmail = employeeEmail;
        this.trainingPublicId = trainingPublicId;
        this.trainingTitle = trainingTitle;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = status;
        this.assignedAt = assignedAt;
        this.completedAt = completedAt;
    }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

    public String getEmployeeEmail() { return employeeEmail; }
    public void setEmployeeEmail(String employeeEmail) { this.employeeEmail = employeeEmail; }

    public UUID getTrainingPublicId() { return trainingPublicId; }
    public void setTrainingPublicId(UUID trainingPublicId) { this.trainingPublicId = trainingPublicId; }

    public String getTrainingTitle() { return trainingTitle; }
    public void setTrainingTitle(String trainingTitle) { this.trainingTitle = trainingTitle; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public TrainingStatus getStatus() { return status; }
    public void setStatus(TrainingStatus status) { this.status = status; }

    public LocalDateTime getAssignedAt() { return assignedAt; }
    public void setAssignedAt(LocalDateTime assignedAt) { this.assignedAt = assignedAt; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
}
