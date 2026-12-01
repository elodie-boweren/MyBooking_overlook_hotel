package com.MyBooking.loyalty.dto;

import jakarta.validation.constraints.*;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021 / OWASP API3:2023): Narrow redeem-points request DTO.
 * {@code userPublicId} is optional and strictly ignored on client self-redemption
 * endpoints (used only by admin redemption endpoints).
 */
public class RedeemPointsRequestDto {

    private UUID userPublicId;

    @NotNull(message = "Points is required")
    @Min(value = 100, message = "Minimum redemption is 100 points")
    @Max(value = 10000, message = "Maximum redemption is 10,000 points per transaction")
    private Integer points;

    @NotBlank(message = "Reason is required")
    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;

    public RedeemPointsRequestDto() {}

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public Integer getPoints() { return points; }
    public void setPoints(Integer points) { this.points = points; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
