package com.MyBooking.common.security;

import org.springframework.security.access.AccessDeniedException;

/**
 * IDP-T07 (T-01): Thrown when an incoming JWT presents an unmapped {@code (iss, sub)}
 * whose email collides with an existing unlinked {@code app_user} row (Case 3).
 *
 * <p>Runtime authentication MUST NEVER auto-link accounts by email (even when
 * {@code email_verified=true}); existing local accounts may only be linked via the
 * controlled offline Admin Migration pipeline.
 */
public class AccountLinkConflictException extends AccessDeniedException {

    public AccountLinkConflictException(String message) {
        super(message);
    }
}
