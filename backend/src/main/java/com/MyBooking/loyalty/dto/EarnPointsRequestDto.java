package com.MyBooking.loyalty.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021 / OWASP API3:2023): Narrow admin earn-points request DTO using UUIDv7.
 */
public class EarnPointsRequestDto {

    @NotNull(message = "User public ID is required")
    private UUID userPublicId;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
    @Digits(integer = 10, fraction = 2, message = "Amount must have at most 10 integer digits and 2 decimal places")
    private BigDecimal amount;

    @NotBlank(message = "Reason is required")
    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;

    private UUID reservationPublicId;

    public EarnPointsRequestDto() {}

    public UUID getUserPublicId() { return userPublicId; }
    public void setUserPublicId(UUID userPublicId) { this.userPublicId = userPublicId; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public UUID getReservationPublicId() { return reservationPublicId; }
    public void setReservationPublicId(UUID reservationPublicId) { this.reservationPublicId = reservationPublicId; }
}
