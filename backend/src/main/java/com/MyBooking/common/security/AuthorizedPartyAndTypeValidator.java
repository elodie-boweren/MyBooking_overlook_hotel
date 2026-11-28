package com.MyBooking.common.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * IDP-T06 (T-09, T-10): Enforces authorized party ({@code azp === "mybooking-bff"}),
 * rejects OIDC {@code logout_token}s ({@code events} claim present) and inappropriate
 * token types ({@code typ="ID"} or {@code typ="Logout"}), enforces non-blank {@code sub},
 * and rejects future {@code iat} timestamps exceeding the allowed 30s clock skew.
 */
public class AuthorizedPartyAndTypeValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_AZP = new OAuth2Error(
            "invalid_token",
            "The authorized party (azp) claim is missing or invalid",
            null
    );
    private static final OAuth2Error INVALID_TOKEN_TYPE = new OAuth2Error(
            "invalid_token",
            "Unsupported or prohibited token type (ID or logout_token rejected)",
            null
    );
    private static final OAuth2Error INVALID_SUBJECT = new OAuth2Error(
            "invalid_token",
            "The subject (sub) claim is missing or blank",
            null
    );
    private static final OAuth2Error INVALID_IAT = new OAuth2Error(
            "invalid_token",
            "The issued-at (iat) claim is missing or exceeds allowed clock skew",
            null
    );

    private final String expectedAzp;
    private final Duration clockSkew;
    private final Clock clock;

    public AuthorizedPartyAndTypeValidator(String expectedAzp, Duration clockSkew) {
        this(expectedAzp, clockSkew, Clock.systemUTC());
    }

    public AuthorizedPartyAndTypeValidator(String expectedAzp, Duration clockSkew, Clock clock) {
        if (!StringUtils.hasText(expectedAzp)) {
            throw new IllegalArgumentException("Expected authorized party (azp) must not be blank");
        }
        this.expectedAzp = expectedAzp.trim();
        this.clockSkew = clockSkew != null ? clockSkew : Duration.ofSeconds(30);
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        // 1. Reject OIDC back-channel logout tokens (carry "events" claim)
        if (jwt.getClaims().containsKey("events")) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_TYPE);
        }

        // 2. Reject explicit ID / Logout token types
        String typ = jwt.getClaimAsString("typ");
        if (StringUtils.hasText(typ) && ("ID".equalsIgnoreCase(typ) || "Logout".equalsIgnoreCase(typ))) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_TYPE);
        }

        // 3. Enforce non-blank subject (sub)
        if (!StringUtils.hasText(jwt.getSubject())) {
            return OAuth2TokenValidatorResult.failure(INVALID_SUBJECT);
        }

        // 4. Enforce authorized party (azp)
        String azp = jwt.getClaimAsString("azp");
        if (!expectedAzp.equals(azp)) {
            return OAuth2TokenValidatorResult.failure(INVALID_AZP);
        }

        // 5. Reject future iat beyond clock skew (<= 30s)
        Instant iat = jwt.getIssuedAt();
        if (iat != null && iat.isAfter(Instant.now(clock).plus(clockSkew))) {
            return OAuth2TokenValidatorResult.failure(INVALID_IAT);
        }

        return OAuth2TokenValidatorResult.success();
    }
}
