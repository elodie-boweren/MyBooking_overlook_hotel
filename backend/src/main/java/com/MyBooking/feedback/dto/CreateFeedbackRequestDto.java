package com.MyBooking.feedback.dto;

import jakarta.validation.constraints.*;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / OWASP API3:2023):
 * Narrow DTO for creating new feedback referencing a reservation by UUIDv7 {@code reservationPublicId}.
 */
public class CreateFeedbackRequestDto {

    @NotNull(message = "Reservation public ID is required")
    private UUID reservationPublicId;

    @NotNull(message = "Rating is required")
    @Min(value = 1, message = "Rating must be at least 1")
    @Max(value = 5, message = "Rating must be at most 5")
    private Integer rating;

    @Size(max = 1000, message = "Comment cannot exceed 1000 characters")
    private String comment;

    public CreateFeedbackRequestDto() {}

    public CreateFeedbackRequestDto(UUID reservationPublicId, Integer rating, String comment) {
        this.reservationPublicId = reservationPublicId;
        this.rating = rating;
        this.comment = comment;
    }

    public UUID getReservationPublicId() { return reservationPublicId; }
    public void setReservationPublicId(UUID reservationPublicId) { this.reservationPublicId = reservationPublicId; }

    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
}
