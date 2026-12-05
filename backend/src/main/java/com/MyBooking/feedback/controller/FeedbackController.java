package com.MyBooking.feedback.controller;

import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.feedback.dto.CreateFeedbackRequestDto;
import com.MyBooking.feedback.dto.FeedbackResponseDto;
import com.MyBooking.feedback.dto.FeedbackSearchCriteriaDto;
import com.MyBooking.feedback.dto.UpdateFeedbackRequestDto;
import com.MyBooking.feedback.service.FeedbackService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * IDP-T08 (ADR-0021 / T-06 / T-07 / milestone-idp-architecture.md §8.2):
 * Controller for client feedback operations using RFC 9562 UUIDv7 identifiers,
 * ownership-scoped anti-oracle 404 responses, and minimal author exposure on public listings.
 */
@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {

    private final FeedbackService feedbackService;

    @Autowired
    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<FeedbackResponseDto> createFeedback(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateFeedbackRequestDto request) {
        FeedbackResponseDto response = feedbackService.createFeedbackByReservationPublicIdAsDto(
            principal.getId(), request.getReservationPublicId(), request.getRating(), request.getComment());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{feedbackPublicId}")
    @PreAuthorize("hasAnyRole('CLIENT', 'EMPLOYEE', 'ADMIN')")
    public ResponseEntity<FeedbackResponseDto> getFeedbackByPublicId(@PathVariable UUID feedbackPublicId) {
        FeedbackResponseDto response = feedbackService.getFeedbackByPublicIdAsDto(feedbackPublicId, false);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{feedbackPublicId}")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<FeedbackResponseDto> updateFeedback(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID feedbackPublicId,
            @Valid @RequestBody UpdateFeedbackRequestDto request) {
        FeedbackResponseDto response = feedbackService.updateFeedbackByPublicIdAsDto(
            feedbackPublicId, principal.getId(), request.getRating(), request.getComment(), false);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{feedbackPublicId}")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Void> deleteFeedback(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID feedbackPublicId) {
        feedbackService.deleteFeedbackByPublicId(feedbackPublicId, principal.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<Page<FeedbackResponseDto>> getMyFeedbacks(
            @AuthenticationPrincipal UserPrincipal principal,
            Pageable pageable) {
        Page<FeedbackResponseDto> response = feedbackService.getFeedbacksByUserIdAsDto(principal.getId(), pageable, false);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/reservation/{reservationPublicId}")
    @PreAuthorize("hasAnyRole('CLIENT', 'EMPLOYEE', 'ADMIN')")
    public ResponseEntity<Page<FeedbackResponseDto>> getFeedbacksByReservation(
            @PathVariable UUID reservationPublicId,
            Pageable pageable) {
        Page<FeedbackResponseDto> response = feedbackService.getFeedbacksByReservationPublicIdAsDto(
            reservationPublicId, pageable, false);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('CLIENT', 'EMPLOYEE', 'ADMIN')")
    public ResponseEntity<Page<FeedbackResponseDto>> searchFeedbacks(
            @ModelAttribute FeedbackSearchCriteriaDto criteria,
            Pageable pageable) {
        Page<FeedbackResponseDto> response = feedbackService.searchFeedbacksAsDto(criteria, pageable, false);
        return ResponseEntity.ok(response);
    }
}
