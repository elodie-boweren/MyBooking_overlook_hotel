package com.MyBooking.announcement.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow announcement reply response DTO exposing RFC 9562 UUIDv7
 * identifiers only ({@code publicId}, {@code announcementPublicId}, {@code userPublicId}).
 */
public class AnnouncementReplyResponseDto {

    private UUID publicId;
    private UUID announcementPublicId;
    private UUID userPublicId;
    private String authorName;
    private String message;
    private LocalDateTime createdAt;

    public AnnouncementReplyResponseDto() {}

    public AnnouncementReplyResponseDto(
            UUID publicId,
            UUID announcementPublicId,
            UUID userPublicId,
            String authorName,
            String message,
            LocalDateTime createdAt
    ) {
        this.publicId = publicId;
        this.announcementPublicId = announcementPublicId;
        this.userPublicId = userPublicId;
        this.authorName = authorName;
        this.message = message;
        this.createdAt = createdAt;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getAnnouncementPublicId() { return announcementPublicId; }
    public void setAnnouncementPublicId(UUID announcementPublicId) { this.announcementPublicId = announcementPublicId; }

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
