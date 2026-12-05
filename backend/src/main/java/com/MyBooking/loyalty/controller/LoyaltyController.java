package com.MyBooking.loyalty.controller;

import com.MyBooking.auth.domain.Role;
import com.MyBooking.common.security.HotelSecurityEvaluator;
import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.loyalty.dto.LoyaltyAccountResponseDto;
import com.MyBooking.loyalty.dto.LoyaltyTransactionResponseDto;
import com.MyBooking.loyalty.dto.PointsCalculationDto;
import com.MyBooking.loyalty.dto.RedeemPointsRequestDto;
import com.MyBooking.loyalty.service.LoyaltyService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * IDP-T09 (ADR-0021 / T-06 / T-07):
 * Client loyalty controller using RFC 9562 UUIDv7 identifiers, strict self-ownership
 * enforcement, and uniform anti-oracle {@code 404 Not Found} responses on peer UUIDs.
 */
@RestController
@RequestMapping("/api/loyalty")
public class LoyaltyController {

    private final LoyaltyService loyaltyService;

    @Autowired
    public LoyaltyController(LoyaltyService loyaltyService) {
        this.loyaltyService = loyaltyService;
    }

    @GetMapping("/account")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<LoyaltyAccountResponseDto> getMyLoyaltyAccount(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(loyaltyService.getLoyaltyAccountByUserIdAsDto(principal.getId()));
    }

    @PostMapping("/account")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<LoyaltyAccountResponseDto> createMyLoyaltyAccount(
            @AuthenticationPrincipal UserPrincipal principal) {
        LoyaltyAccountResponseDto response = loyaltyService.createLoyaltyAccountAsDto(principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Page<LoyaltyTransactionResponseDto>> getMyTransactions(
            @AuthenticationPrincipal UserPrincipal principal,
            Pageable pageable) {
        return ResponseEntity.ok(loyaltyService.getTransactionsByUserIdAsDto(principal.getId(), pageable));
    }

    @PostMapping("/redeem")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<LoyaltyTransactionResponseDto> redeemPoints(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RedeemPointsRequestDto request) {
        // Strictly ignore any client-supplied userPublicId; always bind to authenticated caller
        LoyaltyTransactionResponseDto response = loyaltyService.redeemPointsAsDto(
            principal.getId(), request.getPoints(), request.getReason());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/calculate-points")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<PointsCalculationDto> calculatePoints(@RequestParam BigDecimal amount) {
        return ResponseEntity.ok(loyaltyService.calculatePointsAsDto(amount));
    }

    @GetMapping("/account/{accountPublicId}")
    @PreAuthorize("hasRole('CLIENT') or hasRole('ADMIN') or (hasRole('EMPLOYEE') and @hotelSecurity.isActiveEmployee(authentication) and @hotelSecurity.hasDefaultPropertyAccess(authentication))")
    public ResponseEntity<LoyaltyAccountResponseDto> getLoyaltyAccountByPublicId(
            @PathVariable UUID accountPublicId,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal.getDomainRole() == Role.ADMIN || principal.getDomainRole() == Role.EMPLOYEE) {
            return ResponseEntity.ok(loyaltyService.getLoyaltyAccountByPublicIdAsDto(accountPublicId));
        }
        return ResponseEntity.ok(loyaltyService.getLoyaltyAccountByPublicIdAndUserIdAsDto(accountPublicId, principal.getId()));
    }

    @GetMapping("/account/user/{userPublicId}")
    @PreAuthorize("hasRole('CLIENT') or hasRole('ADMIN') or (hasRole('EMPLOYEE') and @hotelSecurity.isActiveEmployee(authentication) and @hotelSecurity.hasDefaultPropertyAccess(authentication))")
    public ResponseEntity<LoyaltyAccountResponseDto> getLoyaltyAccountByUserPublicId(
            @PathVariable UUID userPublicId,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal.getDomainRole() == Role.CLIENT) {
            if (!userPublicId.equals(principal.getPublicId())) {
                throw HotelSecurityEvaluator.resourceNotFound();
            }
            return ResponseEntity.ok(loyaltyService.getLoyaltyAccountByUserIdAsDto(principal.getId()));
        }
        return ResponseEntity.ok(loyaltyService.getLoyaltyAccountByUserPublicIdAsDto(userPublicId));
    }
}
