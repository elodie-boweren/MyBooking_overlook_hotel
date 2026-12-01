package com.MyBooking.feedback.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021):
 * Narrow feedback reply response DTO exposing RFC 9562 UUIDv7 identifiers only.
 */
public class FeedbackReplyResponseDto {

    private UUID publicId;
    private UUID feedbackPublicId;
    private UUID adminUserPublicId;
    private String adminUserName;
    private String adminUserEmail;
    private String message;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public FeedbackReplyResponseDto() {}

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getFeedbackPublicId() { return feedbackPublicId; }
    public void setFeedbackPublicId(UUID feedbackPublicId) { this.feedbackPublicId = feedbackPublicId; }

    public UUID getAdminUserPublicId() { return adminUserPublicId; }
    public void setAdminUserPublicId(UUID adminUserPublicId) { this.adminUserPublicId = adminUserPublicId; }

    public String getAdminUserName() { return adminUserName; }
    public void setAdminUserName(String adminUserName) { this.adminUserName = adminUserName; }

    public String getAdminUserEmail() { return adminUserEmail; }
    public void setAdminUserEmail(String adminUserEmail) { this.adminUserEmail = adminUserEmail; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
