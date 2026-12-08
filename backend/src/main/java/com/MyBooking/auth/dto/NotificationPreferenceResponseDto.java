package com.MyBooking.auth.dto;

import com.MyBooking.auth.domain.NotificationPreference;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / Discrepancy D-05):
 * Narrow response DTO for Tier B {@link NotificationPreference} scoped by
 * {@code (userPublicId, notificationType)} without exposing internal {@code BIGINT id}
 * or nested JPA {@code User} entities.
 */
public class NotificationPreferenceResponseDto {

    private UUID userPublicId;
    private String notificationType;
    private Boolean emailEnabled;
    private Boolean smsEnabled;
    private Boolean pushEnabled;
    private Boolean isActive;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public NotificationPreferenceResponseDto() {}

    public NotificationPreferenceResponseDto(
            UUID userPublicId,
            String notificationType,
            Boolean emailEnabled,
            Boolean smsEnabled,
            Boolean pushEnabled,
            Boolean isActive,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.userPublicId = userPublicId;
        this.notificationType = notificationType;
        this.emailEnabled = emailEnabled;
        this.smsEnabled = smsEnabled;
        this.pushEnabled = pushEnabled;
        this.isActive = isActive;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static NotificationPreferenceResponseDto from(NotificationPreference preference) {
        return new NotificationPreferenceResponseDto(
            preference.getUser() != null ? preference.getUser().getPublicId() : null,
            preference.getNotificationType(),
            preference.getEmailEnabled(),
            preference.getSmsEnabled(),
            preference.getPushEnabled(),
            preference.getIsActive(),
            preference.getCreatedAt(),
            preference.getUpdatedAt()
        );
    }

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }

    public Boolean getEmailEnabled() { return emailEnabled; }
    public void setEmailEnabled(Boolean emailEnabled) { this.emailEnabled = emailEnabled; }

    public Boolean getSmsEnabled() { return smsEnabled; }
    public void setSmsEnabled(Boolean smsEnabled) { this.smsEnabled = smsEnabled; }

    public Boolean getPushEnabled() { return pushEnabled; }
    public void setPushEnabled(Boolean pushEnabled) { this.pushEnabled = pushEnabled; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
