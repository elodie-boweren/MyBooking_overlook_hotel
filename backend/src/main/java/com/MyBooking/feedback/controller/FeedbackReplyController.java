package com.MyBooking.feedback.controller;

import com.MyBooking.common.security.UserPrincipal;
import com.MyBooking.feedback.dto.CreateReplyRequestDto;
import com.MyBooking.feedback.dto.FeedbackReplyResponseDto;
import com.MyBooking.feedback.dto.UpdateReplyRequestDto;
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
 * IDP-T08 (ADR-0021 / T-08):
 * Controller for feedback replies using RFC 9562 UUIDv7 identifiers and
 * active-employee / single-property guards on staff endpoints.
 */
@RestController
@RequestMapping("/api/feedback-replies")
public class FeedbackReplyController {

    private final FeedbackService feedbackService;

    @Autowired
    public FeedbackReplyController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping("/feedback/{feedbackPublicId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and @hotelSecurity.isActiveEmployee(authentication) and @hotelSecurity.hasDefaultPropertyAccess(authentication))")
    public ResponseEntity<FeedbackReplyResponseDto> createReply(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID feedbackPublicId,
            @Valid @RequestBody CreateReplyRequestDto request) {
        FeedbackReplyResponseDto response = feedbackService.createFeedbackReplyByFeedbackPublicIdAsDto(
            feedbackPublicId, principal.getId(), request.getMessage());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{replyPublicId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE', 'CLIENT')")
    public ResponseEntity<FeedbackReplyResponseDto> getReplyByPublicId(@PathVariable UUID replyPublicId) {
        FeedbackReplyResponseDto response = feedbackService.getFeedbackReplyByPublicIdAsDto(replyPublicId);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{replyPublicId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and @hotelSecurity.isActiveEmployee(authentication) and @hotelSecurity.hasDefaultPropertyAccess(authentication))")
    public ResponseEntity<FeedbackReplyResponseDto> updateReply(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID replyPublicId,
            @Valid @RequestBody UpdateReplyRequestDto request) {
        FeedbackReplyResponseDto response = feedbackService.updateFeedbackReplyByPublicIdAsDto(
            replyPublicId, principal.getId(), request.getMessage());
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{replyPublicId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and @hotelSecurity.isActiveEmployee(authentication) and @hotelSecurity.hasDefaultPropertyAccess(authentication))")
    public ResponseEntity<Void> deleteReply(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID replyPublicId) {
        feedbackService.deleteReplyByPublicId(replyPublicId, principal.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/feedback/{feedbackPublicId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE', 'CLIENT')")
    public ResponseEntity<Page<FeedbackReplyResponseDto>> getRepliesByFeedback(
            @PathVariable UUID feedbackPublicId,
            Pageable pageable) {
        Page<FeedbackReplyResponseDto> response = feedbackService.getFeedbackRepliesByFeedbackPublicIdAsDto(
            feedbackPublicId, pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and @hotelSecurity.isActiveEmployee(authentication) and @hotelSecurity.hasDefaultPropertyAccess(authentication))")
    public ResponseEntity<Page<FeedbackReplyResponseDto>> getMyReplies(
            @AuthenticationPrincipal UserPrincipal principal,
            Pageable pageable) {
        Page<FeedbackReplyResponseDto> response = feedbackService.getFeedbackRepliesByAdminEmployeeIdAsDto(
            principal.getId(), pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<FeedbackReplyResponseDto>> getAllReplies(Pageable pageable) {
        Page<FeedbackReplyResponseDto> response = feedbackService.getAllFeedbackRepliesAsDto(pageable);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/recent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<FeedbackReplyResponseDto>> getRecentReplies(
            @RequestParam(defaultValue = "7") int days,
            Pageable pageable) {
        Page<FeedbackReplyResponseDto> response = feedbackService.getRecentFeedbackRepliesAsDto(days, pageable);
        return ResponseEntity.ok(response);
    }
}
