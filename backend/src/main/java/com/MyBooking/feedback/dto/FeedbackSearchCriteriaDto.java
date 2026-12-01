package com.MyBooking.feedback.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021):
 * Feedback search criteria DTO accepting UUIDv7 {@code userPublicId} and {@code reservationPublicId}.
 */
public class FeedbackSearchCriteriaDto {

    private UUID userPublicId;
    private UUID reservationPublicId;
    private Integer minRating;
    private Integer maxRating;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private Boolean hasComments;

    public FeedbackSearchCriteriaDto() {}

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public UUID getReservationPublicId() { return reservationPublicId; }
    public void setReservationPublicId(UUID reservationPublicId) { this.reservationPublicId = reservationPublicId; }

    public Integer getMinRating() { return minRating; }
    public void setMinRating(Integer minRating) { this.minRating = minRating; }

    public Integer getMaxRating() { return maxRating; }
    public void setMaxRating(Integer maxRating) { this.maxRating = maxRating; }

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public Boolean getHasComments() { return hasComments; }
    public void setHasComments(Boolean hasComments) { this.hasComments = hasComments; }
}
