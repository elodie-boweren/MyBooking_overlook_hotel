package com.MyBooking.feedback.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / milestone-idp-architecture.md §8.2):
 * Narrow feedback response DTO exposing RFC 9562 UUIDv7 identifiers only.
 * {@code userPublicId} is omitted on public/client feedback listings and populated
 * only in administrative contexts.
 */
public class FeedbackResponseDto {

    private UUID publicId;
    private UUID reservationPublicId;
    private String reservationNumber;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private UUID userPublicId;

    private String userName;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String userEmail;

    private Integer rating;
    private String comment;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<FeedbackReplyResponseDto> replies;
    private Long replyCount;

    public FeedbackResponseDto() {}

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getReservationPublicId() { return reservationPublicId; }
    public void setReservationPublicId(UUID reservationPublicId) { this.reservationPublicId = reservationPublicId; }

    public String getReservationNumber() { return reservationNumber; }
    public void setReservationNumber(String reservationNumber) { this.reservationNumber = reservationNumber; }

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public List<FeedbackReplyResponseDto> getReplies() { return replies; }
    public void setReplies(List<FeedbackReplyResponseDto> replies) { this.replies = replies; }

    public Long getReplyCount() { return replyCount; }
    public void setReplyCount(Long replyCount) { this.replyCount = replyCount; }
}
