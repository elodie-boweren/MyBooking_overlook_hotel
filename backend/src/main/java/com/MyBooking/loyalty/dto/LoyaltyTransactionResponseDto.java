package com.MyBooking.loyalty.dto;

import com.MyBooking.loyalty.domain.LoyaltyTxType;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021): Narrow loyalty transaction response DTO exposing RFC 9562 UUIDv7
 * identifiers only ({@code publicId}, {@code accountPublicId}, {@code userPublicId},
 * optional {@code reservationPublicId}).
 */
public class LoyaltyTransactionResponseDto {

    private UUID publicId;
    private UUID accountPublicId;
    private UUID userPublicId;
    private String userName;
    private String userEmail;
    private LoyaltyTxType type;
    private Integer points;
    private UUID reservationPublicId;
    private String reservationNumber;
    private LocalDateTime createdAt;

    public LoyaltyTransactionResponseDto() {}

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public UUID getAccountPublicId() { return accountPublicId; }
    public void setAccountPublicId(UUID accountPublicId) { this.accountPublicId = accountPublicId; }

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public LoyaltyTxType getType() { return type; }
    public void setType(LoyaltyTxType type) { this.type = type; }

    public Integer getPoints() { return points; }
    public void setPoints(Integer points) { this.points = points; }

    public UUID getReservationPublicId() { return reservationPublicId; }
    public void setReservationPublicId(UUID reservationPublicId) { this.reservationPublicId = reservationPublicId; }

    public String getReservationNumber() { return reservationNumber; }
    public void setReservationNumber(String reservationNumber) { this.reservationNumber = reservationNumber; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
