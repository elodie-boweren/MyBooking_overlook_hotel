package com.MyBooking.common.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * IDP-T06: Test-classpath-only RSA-2048 RS256 JWKS configuration.
 *
 * <p>Provides an in-memory RS256 {@link JwtDecoder} wired with the EXACT production
 * {@link SecurityConfig#buildTokenValidator(String, String, String)} pipeline so all
 * Spring Boot tests exercise real RS256 signature verification, iss, aud, azp, exp/nbf/iat,
 * and token-type validation without reaching an external Keycloak server.
 *
 * <p>Zero test-only security hooks or profile bypasses exist in {@code src/main/java}.
 */
@TestConfiguration
@Profile("test")
public class TestSecurityConfig {

    public static final String TEST_KEY_ID = "test-rs256-kid-1";
    public static final String TEST_ISSUER = "http://127.0.0.1:8180/realms/mybooking";
    public static final String TEST_AUDIENCE = "mybooking-api";
    public static final String TEST_AZP = "mybooking-bff";

    private static final RSAKey TEST_RSA_KEY = generateRsaKey(TEST_KEY_ID);

    public static RSAKey generateRsaKey(String kid) {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(2048);
            KeyPair pair = kpg.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyID(kid)
                    .build();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA algorithm unavailable", e);
        }
    }

    public static RSAKey getTestRsaKey() {
        return TEST_RSA_KEY;
    }

    /**
     * Signs a valid RS256 Keycloak-shaped access token with our test RSA keypair.
     */
    public static String signAccessToken(Long userId, String email, String role) {
        return signAccessToken(TEST_RSA_KEY, TEST_ISSUER, List.of(TEST_AUDIENCE), TEST_AZP,
                email, userId, email, true, List.of(role.startsWith("ROLE_") ? role : "ROLE_" + role),
                Instant.now(), Instant.now().plusSeconds(300));
    }

    public static String signAccessToken(
            RSAKey signingKey,
            String issuer,
            List<String> audience,
            String azp,
            String subject,
            Long userId,
            String email,
            Boolean emailVerified,
            List<String> realmRoles,
            Instant issuedAt,
            Instant expiresAt
    ) {
        try {
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .subject(subject)
                    .audience(audience)
                    .issueTime(Date.from(issuedAt))
                    .expirationTime(Date.from(expiresAt))
                    .claim("azp", azp)
                    .claim("typ", "Bearer");
            if (userId != null) {
                claims.claim("userId", userId);
            }
            if (email != null) {
                claims.claim("email", email);
            }
            if (emailVerified != null) {
                claims.claim("email_verified", emailVerified);
            }
            if (realmRoles != null) {
                claims.claim("realm_access", Map.of("roles", realmRoles));
                if (!realmRoles.isEmpty()) {
                    claims.claim("role", realmRoles.get(0).replaceFirst("^ROLE_", ""));
                }
            }
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(),
                    claims.build()
            );
            jwt.sign(new RSASSASigner(signingKey.toRSAPrivateKey()));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign test RS256 JWT", e);
        }
    }

    @Bean
    @Primary
    public JwtDecoder testRs256JwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri:" + TEST_ISSUER + "}") String issuerUri,
            @Value("${app.security.jwt.expected-audience:" + TEST_AUDIENCE + "}") String expectedAudience,
            @Value("${app.security.jwt.expected-azp:" + TEST_AZP + "}") String expectedAzp
    ) {
        DefaultJWTProcessor<SecurityContext> jwtProcessor = new DefaultJWTProcessor<>();
        ImmutableJWKSet<SecurityContext> jwkSource = new ImmutableJWKSet<>(new JWKSet(TEST_RSA_KEY.toPublicJWK()));
        jwtProcessor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, jwkSource));

        NimbusJwtDecoder decoder = new NimbusJwtDecoder(jwtProcessor);
        decoder.setJwtValidator(SecurityConfig.buildTokenValidator(issuerUri, expectedAudience, expectedAzp));
        return decoder;
    }
}
