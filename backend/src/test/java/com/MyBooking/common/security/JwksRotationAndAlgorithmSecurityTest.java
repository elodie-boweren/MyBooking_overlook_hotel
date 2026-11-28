package com.MyBooking.common.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * IDP-T06 (T-09, T-10, SEC-STD-001 §2.5):
 * Live local HTTP JWKS server test verifying:
 * - RS256 key rotation (kid-1 -> kid-2)
 * - Fail-closed rejection on unknown kid-3 when JWKS responds 200 without kid-3
 * - Fail-closed rejection on unknown kid-4 when JWKS fails/500s
 * - Resilience: cached kid-2 remains accepted during a brief JWKS outage
 * - Strict RS256-only algorithm enforcement: alg:none, ES256, and HS256 (RSA public-key confusion) all rejected
 * - ID token (aud="mybooking-bff") and logout_token (events claim) rejected
 */
class JwksRotationAndAlgorithmSecurityTest {

    private static final String ISSUER = "http://127.0.0.1:8180/realms/mybooking";
    private static final String AUD = "mybooking-api";
    private static final String AZP = "mybooking-bff";

    private HttpServer jwksServer;
    private final AtomicReference<String> currentJwksJson = new AtomicReference<>();
    private final AtomicBoolean simulateOutage = new AtomicBoolean(false);
    private JwtDecoder decoder;
    private RSAKey rsaKey1;
    private RSAKey rsaKey2;
    private RSAKey rsaKeyUnknown3;
    private RSAKey rsaKeyUnknown4;

    @BeforeEach
    void setUp() throws Exception {
        rsaKey1 = TestSecurityConfig.generateRsaKey("kid-1");
        rsaKey2 = TestSecurityConfig.generateRsaKey("kid-2");
        rsaKeyUnknown3 = TestSecurityConfig.generateRsaKey("kid-3");
        rsaKeyUnknown4 = TestSecurityConfig.generateRsaKey("kid-4");

        currentJwksJson.set(new JWKSet(rsaKey1.toPublicJWK()).toString());
        simulateOutage.set(false);

        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/certs", exchange -> {
            if (simulateOutage.get()) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            byte[] body = currentJwksJson.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        jwksServer.start();

        String jwksUri = "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/certs";
        SecurityConfig config = new SecurityConfig();
        decoder = config.jwtDecoder(ISSUER, jwksUri, AUD, AZP);
    }

    @AfterEach
    void tearDown() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Test
    @DisplayName("JWKS key rotation (kid-1 -> kid-2), fail-closed unknown kid-3 & kid-4, and cached kid-2 outage resilience")
    void jwksRotationUnknownKidAndOutageResilience() {
        Instant now = Instant.now();

        // 1. Token signed with kid-1 succeeds
        String token1 = TestSecurityConfig.signAccessToken(
                rsaKey1, ISSUER, List.of(AUD), AZP, "sub-1", 1L, "u@hotel.com", true, List.of("ROLE_CLIENT"),
                now, now.plusSeconds(300));
        Jwt decoded1 = decoder.decode(token1);
        assertThat(decoded1.getSubject()).isEqualTo("sub-1");

        // 2. Rotate JWKS to kid-2 -> token signed with kid-2 triggers JWKS refresh and succeeds
        currentJwksJson.set(new JWKSet(rsaKey2.toPublicJWK()).toString());
        String token2 = TestSecurityConfig.signAccessToken(
                rsaKey2, ISSUER, List.of(AUD), AZP, "sub-2", 2L, "u2@hotel.com", true, List.of("ROLE_CLIENT"),
                now, now.plusSeconds(300));
        Jwt decoded2 = decoder.decode(token2);
        assertThat(decoded2.getSubject()).isEqualTo("sub-2");

        // 3. Unknown kid-3 when JWKS responds 200 without kid-3 -> FAIL CLOSED
        String tokenUnknown3 = TestSecurityConfig.signAccessToken(
                rsaKeyUnknown3, ISSUER, List.of(AUD), AZP, "sub-3", 3L, "u3@hotel.com", true, List.of("ROLE_CLIENT"),
                now, now.plusSeconds(300));
        assertThatThrownBy(() -> decoder.decode(tokenUnknown3)).isInstanceOf(JwtException.class);

        // 4. Simulate JWKS outage (HTTP 503):
        //    (a) Cached kid-2 MUST still be accepted during brief JWKS outage (SEC-STD-001 §2.5)
        simulateOutage.set(true);
        Jwt decoded2DuringOutage = decoder.decode(token2);
        assertThat(decoded2DuringOutage.getSubject()).isEqualTo("sub-2");

        //    (b) Unknown kid-4 during JWKS outage MUST FAIL CLOSED (JwtException -> 401)
        String tokenUnknown4 = TestSecurityConfig.signAccessToken(
                rsaKeyUnknown4, ISSUER, List.of(AUD), AZP, "sub-4", 4L, "u4@hotel.com", true, List.of("ROLE_CLIENT"),
                now, now.plusSeconds(300));
        assertThatThrownBy(() -> decoder.decode(tokenUnknown4)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("RS256-only policy rejects alg:none, ES256, HS256 RSA public-key confusion, ID token, and logout_token (T-09, T-10)")
    void rs256OnlyAlgorithmAndTokenTypeNegativeTests() throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet validClaims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject("sub-attacker")
                .audience(List.of(AUD))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("azp", AZP)
                .build();

        // 1. alg: none -> REJECT
        String algNoneToken = new PlainJWT(validClaims).serialize();
        assertThatThrownBy(() -> decoder.decode(algNoneToken)).isInstanceOf(JwtException.class);

        // 2. Validly signed ES256 token -> REJECT (RS256-only policy)
        ECKey ecKey = new ECKeyGenerator(Curve.P_256).keyID("ec-kid-1").generate();
        SignedJWT es256Jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("ec-kid-1").build(), validClaims);
        es256Jwt.sign(new ECDSASigner(ecKey));
        assertThatThrownBy(() -> decoder.decode(es256Jwt.serialize())).isInstanceOf(JwtException.class);

        // 3. HS256 key-confusion attack signed with RSA public key bytes -> REJECT
        byte[] rsaPublicKeyBytes = rsaKey1.toRSAPublicKey().getEncoded();
        SignedJWT hs256ConfusionJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(rsaKey1.getKeyID()).build(),
                validClaims
        );
        hs256ConfusionJwt.sign(new MACSigner(rsaPublicKeyBytes));
        assertThatThrownBy(() -> decoder.decode(hs256ConfusionJwt.serialize())).isInstanceOf(JwtException.class);

        // 4. Validly signed RS256 ID token (aud="mybooking-bff", missing "mybooking-api") -> REJECT
        JWTClaimsSet idTokenClaims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject("sub-user")
                .audience("mybooking-bff")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("azp", AZP)
                .claim("typ", "ID")
                .build();
        SignedJWT idToken = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey1.getKeyID()).build(),
                idTokenClaims
        );
        idToken.sign(new RSASSASigner(rsaKey1.toRSAPrivateKey()));
        assertThatThrownBy(() -> decoder.decode(idToken.serialize())).isInstanceOf(JwtException.class);

        // 5. Validly signed RS256 back-channel logout_token (carries "events" claim) -> REJECT
        JWTClaimsSet logoutTokenClaims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject("sub-user")
                .audience(List.of(AUD))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(120)))
                .claim("azp", AZP)
                .claim("events", Map.of("http://schemas.openid.net/event/backchannel-logout", Map.of()))
                .build();
        SignedJWT logoutToken = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey1.getKeyID()).build(),
                logoutTokenClaims
        );
        logoutToken.sign(new RSASSASigner(rsaKey1.toRSAPrivateKey()));
        assertThatThrownBy(() -> decoder.decode(logoutToken.serialize())).isInstanceOf(JwtException.class);
    }
}
