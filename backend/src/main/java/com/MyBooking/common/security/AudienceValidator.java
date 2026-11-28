package com.MyBooking.common.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * IDP-T06 (T-09): Enforces that every incoming API JWT carries the required
 * audience claim (default {@code "mybooking-api"}).
 *
 * <p>Because Keycloak's {@code mybooking-api-audience} protocol mapper injects
 * {@code "mybooking-api"} into access tokens only ({@code id.token.claim=false}),
 * OIDC ID tokens carrying {@code aud="mybooking-bff"} are deterministically rejected
 * with {@code 401 Unauthorized} without relying on {@code typ="ID"}.
 */
public class AudienceValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_AUDIENCE = new OAuth2Error(
            "invalid_token",
            "The required audience claim is missing or invalid",
            null
    );

    private final String expectedAudience;

    public AudienceValidator(String expectedAudience) {
        if (!StringUtils.hasText(expectedAudience)) {
            throw new IllegalArgumentException("Expected JWT audience must not be blank");
        }
        this.expectedAudience = expectedAudience.trim();
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        List<String> audiences = jwt.getAudience();
        if (audiences != null && audiences.contains(expectedAudience)) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(INVALID_AUDIENCE);
    }
}
