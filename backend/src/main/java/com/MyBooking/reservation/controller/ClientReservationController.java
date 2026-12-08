package com.MyBooking.reservation.controller;

import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.reservation.domain.ReservationStatus;
import com.MyBooking.reservation.dto.ReservationCreateRequestDto;
import com.MyBooking.reservation.dto.ReservationResponseDto;
import com.MyBooking.reservation.dto.ReservationUpdateRequestDto;
import com.MyBooking.reservation.service.ReservationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / T-06 / T-07 / OWASP API3:2023):
 * Controller for client-specific reservation operations using RFC 9562 UUIDv7
 * {@code publicId} identifiers, strict server-side ownership scoping, and
 * uniform anti-oracle {@code 404 Not Found} responses.
 */
@RestController
@RequestMapping("/api/client/reservations")
public class ClientReservationController {

    @Autowired
    private ReservationService reservationService;

    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<ReservationResponseDto> createReservation(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ReservationCreateRequestDto request) {
        Long clientId = principal.getId();

        ReservationResponseDto response;
        if (request.getPointsUsed() != null && request.getPointsUsed() > 0) {
            response = reservationService.createReservationWithPoints(request, clientId);
        } else {
            response = reservationService.createReservation(request, clientId);
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Page<ReservationResponseDto>> getMyReservations(
            @AuthenticationPrincipal UserPrincipal principal,
            Pageable pageable) {
        Page<ReservationResponseDto> reservations = reservationService.getReservationsByClientId(principal.getId(), pageable);
        return ResponseEntity.ok(reservations);
    }

    @GetMapping("/search")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Page<ReservationResponseDto>> searchMyReservations(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) UUID roomPublicId,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(required = false) String checkInFrom,
            @RequestParam(required = false) String checkInTo,
            @RequestParam(required = false) String checkOutFrom,
            @RequestParam(required = false) String checkOutTo,
            Pageable pageable) {
        LocalDate parsedCheckInFrom = (checkInFrom != null && !checkInFrom.trim().isEmpty()) ? LocalDate.parse(checkInFrom) : null;
        LocalDate parsedCheckInTo = (checkInTo != null && !checkInTo.trim().isEmpty()) ? LocalDate.parse(checkInTo) : null;
        LocalDate parsedCheckOutFrom = (checkOutFrom != null && !checkOutFrom.trim().isEmpty()) ? LocalDate.parse(checkOutFrom) : null;
        LocalDate parsedCheckOutTo = (checkOutTo != null && !checkOutTo.trim().isEmpty()) ? LocalDate.parse(checkOutTo) : null;

        Page<ReservationResponseDto> reservations = reservationService.searchReservationsByPublicCriteria(
            null,
            roomPublicId,
            status,
            parsedCheckInFrom,
            parsedCheckInTo,
            parsedCheckOutFrom,
            parsedCheckOutTo,
            principal.getId(),
            pageable
        );
        return ResponseEntity.ok(reservations);
    }

    @GetMapping("/{reservationPublicId}")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<ReservationResponseDto> getReservation(
            @PathVariable UUID reservationPublicId,
            @AuthenticationPrincipal UserPrincipal principal) {
        ReservationResponseDto reservation = reservationService.getReservationByPublicIdAndClientId(
            reservationPublicId, principal.getId());
        return ResponseEntity.ok(reservation);
    }

    @PutMapping("/{reservationPublicId}")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<ReservationResponseDto> updateReservation(
            @PathVariable UUID reservationPublicId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ReservationUpdateRequestDto request) {
        ReservationResponseDto updatedReservation = reservationService.updateReservationByPublicId(
            reservationPublicId, request, principal.getId());
        return ResponseEntity.ok(updatedReservation);
    }

    @DeleteMapping("/{reservationPublicId}")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Void> cancelReservation(
            @PathVariable UUID reservationPublicId,
            @AuthenticationPrincipal UserPrincipal principal) {
        reservationService.cancelReservationByPublicId(reservationPublicId, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
