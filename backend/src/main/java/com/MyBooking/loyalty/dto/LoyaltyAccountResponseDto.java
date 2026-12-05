package com.MyBooking.loyalty.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow loyalty account response DTO exposing RFC 9562 UUIDv7
 * identifiers only ({@code publicId}, {@code userPublicId}).
 */
public class LoyaltyAccountResponseDto {

    private UUID publicId;
    private UUID userPublicId;
    private String userName;
    private String userEmail;
    private Integer balance;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public LoyaltyAccountResponseDto() {}

    public LoyaltyAccountResponseDto(
            UUID publicId,
            UUID userPublicId,
            String userName,
            String userEmail,
            Integer balance,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.publicId = publicId;
        this.userPublicId = userPublicId;
        this.userName = userName;
        this.userEmail = userEmail;
        this.balance = balance;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public Integer getBalance() { return balance; }
    public void setBalance(Integer balance) { this.balance = balance; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
