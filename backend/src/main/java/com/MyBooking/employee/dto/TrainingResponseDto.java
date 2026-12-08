package com.MyBooking.employee.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow training response DTO exposing UUIDv7 {@code publicId}.
 */
public class TrainingResponseDto {

    private UUID publicId;
    private String title;
    private LocalDate startDate;
    private LocalDate endDate;

    public TrainingResponseDto() {}

    public TrainingResponseDto(UUID publicId, String title, LocalDate startDate, LocalDate endDate) {
        this.publicId = publicId;
        this.title = title;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
}
