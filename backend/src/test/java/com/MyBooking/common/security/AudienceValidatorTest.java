package com.MyBooking.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IDP-T06: Unit tests for {@link AudienceValidator}, {@link AuthorizedPartyAndTypeValidator},
 * and the composed production {@link SecurityConfig#buildTokenValidator(String, String, String)} pipeline.
 */
class AudienceValidatorTest {

    private static final String ISSUER = "https://idp.mybooking.example/realms/mybooking";
    private static final String AUD = "mybooking-api";
    private static final String AZP = "mybooking-bff";

    private Jwt buildJwt(Map<String, Object> extraClaims, Instant iat, Instant exp) {
        Jwt.Builder builder = Jwt.withTokenValue("mock.jwt.value")
                .header("alg", "RS256")
                .header("kid", "kid-1")
                .issuer(ISSUER)
                .subject("00000000-0000-4000-a000-000000000003")
                .audience(List.of(AUD, "account"))
                .issuedAt(iat)
                .expiresAt(exp)
                .claim("azp", AZP)
                .claim("typ", "Bearer");
        extraClaims.forEach(builder::claim);
        return builder.build();
    }

    @Test
    @DisplayName("Valid RS256 access token with iss, aud='mybooking-api', azp='mybooking-bff', and valid timestamps passes")
    void validAccessToken_ShouldPassAllValidators() {
        OAuth2TokenValidator<Jwt> validator = SecurityConfig.buildTokenValidator(ISSUER, AUD, AZP);
        Instant now = Instant.now();
        Jwt jwt = buildJwt(Map.of(), now.minusSeconds(10), now.plusSeconds(290));

        OAuth2TokenValidatorResult result = validator.validate(jwt);
        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    @DisplayName("Keycloak ID token carrying aud='mybooking-bff' (without 'mybooking-api') is rejected by AudienceValidator (T-09)")
    void idTokenWithBffAudienceOnly_ShouldBeRejected() {
        AudienceValidator validator = new AudienceValidator(AUD);
        Instant now = Instant.now();
        Jwt idToken = Jwt.withTokenValue("mock.id.token")
                .header("alg", "RS256")
                .issuer(ISSUER)
                .subject("sub-1")
                .audience(List.of("mybooking-bff"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("azp", AZP)
                .build();

        assertThat(validator.validate(idToken).hasErrors()).isTrue();
    }

    @Test
    @DisplayName("OIDC Back-Channel logout_token carrying 'events' claim is rejected (T-09)")
    void logoutTokenWithEventsClaim_ShouldBeRejected() {
        AuthorizedPartyAndTypeValidator validator = new AuthorizedPartyAndTypeValidator(AZP, Duration.ofSeconds(30));
        Instant now = Instant.now();
        Jwt logoutToken = buildJwt(
                Map.of("events", Map.of("http://schemas.openid.net/event/backchannel-logout", Map.of())),
                now, now.plusSeconds(120)
        );

        assertThat(validator.validate(logoutToken).hasErrors()).isTrue();
    }

    @Test
    @DisplayName("Wrong azp, blank sub, or future iat beyond 30s skew is rejected (T-09, T-10)")
    void wrongAzpBlankSubAndFutureIat_ShouldBeRejected() {
        Instant fixedNow = Instant.parse("2026-11-28T08:00:00Z");
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);
        AuthorizedPartyAndTypeValidator validator =
                new AuthorizedPartyAndTypeValidator(AZP, Duration.ofSeconds(30), fixedClock);

        // Wrong azp
        Jwt wrongAzp = buildJwt(Map.of("azp", "some-other-client"), fixedNow, fixedNow.plusSeconds(300));
        assertThat(validator.validate(wrongAzp).hasErrors()).isTrue();

        // Blank subject
        Jwt blankSub = Jwt.withTokenValue("mock")
                .header("alg", "RS256")
                .issuer(ISSUER)
                .subject("   ")
                .audience(List.of(AUD))
                .issuedAt(fixedNow)
                .expiresAt(fixedNow.plusSeconds(300))
                .claim("azp", AZP)
                .build();
        assertThat(validator.validate(blankSub).hasErrors()).isTrue();

        // Future iat within 29s skew -> PASS
        Jwt iatWithinSkew = buildJwt(Map.of(), fixedNow.plusSeconds(29), fixedNow.plusSeconds(300));
        assertThat(validator.validate(iatWithinSkew).hasErrors()).isFalse();

        // Future iat beyond 30s skew (+35s) -> REJECT
        Jwt iatBeyondSkew = buildJwt(Map.of(), fixedNow.plusSeconds(35), fixedNow.plusSeconds(300));
        assertThat(validator.validate(iatBeyondSkew).hasErrors()).isTrue();
    }

    @Test
    @DisplayName("Wrong issuer and expired token beyond 30s skew are rejected by production pipeline")
    void wrongIssuerAndExpiredBeyond30sSkew_ShouldBeRejected() {
        OAuth2TokenValidator<Jwt> validator = SecurityConfig.buildTokenValidator(ISSUER, AUD, AZP);
        Instant now = Instant.now();

        Jwt wrongIss = Jwt.withTokenValue("mock")
                .header("alg", "RS256")
                .issuer("https://evil.idp.example/realms/mybooking")
                .subject("sub-1")
                .audience(List.of(AUD))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("azp", AZP)
                .build();
        assertThat(validator.validate(wrongIss).hasErrors()).isTrue();

        // Expired by 25s (within 30s skew) -> PASS
        Jwt expWithinSkew = buildJwt(Map.of(), now.minusSeconds(325), now.minusSeconds(25));
        assertThat(validator.validate(expWithinSkew).hasErrors()).isFalse();

        // Expired by 35s (beyond 30s skew) -> REJECT
        Jwt expBeyondSkew = buildJwt(Map.of(), now.minusSeconds(335), now.minusSeconds(35));
        assertThat(validator.validate(expBeyondSkew).hasErrors()).isTrue();
    }
}
