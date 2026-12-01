package com.MyBooking.event.controller;

import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.event.domain.EventBookingStatus;
import com.MyBooking.event.dto.EventBookingCreateRequestDto;
import com.MyBooking.event.dto.EventBookingResponseDto;
import com.MyBooking.event.service.EventService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * IDP-T09 (ADR-0021 / T-06 / T-07): Event booking controller using RFC 9562 UUIDv7
 * identifiers and ownership-scoped uniform anti-oracle 404 responses.
 */
@RestController
@RequestMapping("/api/event-bookings")
public class EventBookingController {

    private final EventService eventService;

    public EventBookingController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<EventBookingResponseDto> createEventBooking(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody EventBookingCreateRequestDto request) {
        EventBookingResponseDto booking = eventService.createEventBookingAsDto(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(booking);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Page<EventBookingResponseDto>> getMyEventBookings(
            @AuthenticationPrincipal UserPrincipal principal,
            Pageable pageable) {
        return ResponseEntity.ok(eventService.getEventBookingsByUserAsDto(principal.getId(), pageable));
    }

    @GetMapping("/{bookingPublicId}")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<EventBookingResponseDto> getEventBookingByPublicId(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID bookingPublicId) {
        return ResponseEntity.ok(eventService.getEventBookingByPublicIdAsDto(bookingPublicId, principal.getId()));
    }

    @PutMapping("/{bookingPublicId}/cancel")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<EventBookingResponseDto> cancelEventBooking(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID bookingPublicId,
            @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(eventService.cancelEventBookingByPublicIdAsDto(bookingPublicId, principal.getId(), reason));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<EventBookingResponseDto>> getAllEventBookings(Pageable pageable) {
        return ResponseEntity.ok(eventService.getAllEventBookingsAsDto(pageable));
    }

    @GetMapping("/admin/{bookingPublicId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventBookingResponseDto> getEventBookingByPublicIdAdmin(@PathVariable UUID bookingPublicId) {
        return ResponseEntity.ok(eventService.getEventBookingByPublicIdAsDto(bookingPublicId));
    }

    @PutMapping("/{bookingPublicId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EventBookingResponseDto> updateEventBookingStatus(
            @PathVariable UUID bookingPublicId,
            @RequestParam EventBookingStatus status) {
        return ResponseEntity.ok(eventService.updateEventBookingStatusByPublicIdAsDto(bookingPublicId, status));
    }
}
