package com.MyBooking.employee.dto;

import com.MyBooking.employee.domain.TaskStatus;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow task response DTO exposing RFC 9562 UUIDv7 identifiers only
 * ({@code publicId}, {@code employeePublicId}).
 */
public class TaskResponseDto {

    private UUID publicId;
    private UUID employeePublicId;
    private String employeeName;
    private String employeeEmail;
    private String title;
    private String description;
    private TaskStatus status;
    private String note;
    private String photoUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public TaskResponseDto() {}

    public TaskResponseDto(
            UUID publicId,
            UUID employeePublicId,
            String employeeName,
            String employeeEmail,
            String title,
            String description,
            TaskStatus status,
            String note,
            String photoUrl,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.publicId = publicId;
        this.employeePublicId = employeePublicId;
        this.employeeName = employeeName;
        this.employeeEmail = employeeEmail;
        this.title = title;
        this.description = description;
        this.status = status;
        this.note = note;
        this.photoUrl = photoUrl;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getEmployeePublicId() { return employeePublicId; }
    public void setEmployeePublicId(UUID employeePublicId) { this.employeePublicId = employeePublicId; }

    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

    public String getEmployeeEmail() { return employeeEmail; }
    public void setEmployeeEmail(String employeeEmail) { this.employeeEmail = employeeEmail; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public TaskStatus getStatus() { return status; }
    public void setStatus(TaskStatus status) { this.status = status; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
