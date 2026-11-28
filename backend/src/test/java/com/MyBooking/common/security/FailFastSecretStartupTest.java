package com.MyBooking.common.security;

import com.MyBooking.common.config.CorsConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * IDP-T06 (T-11): Verifies production SecurityConfig fails closed when issuer-uri
 * or jwk-set-uri is missing, loads NimbusJwtDecoder (RS256) when configured, and
 * contains zero TestSecurityConfig beans in non-test production configuration.
 */
class FailFastSecretStartupTest {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    @DisplayName("jwtDecoder bean should throw IllegalStateException if issuer-uri or jwk-set-uri is missing")
    void shouldFailWhenIssuerOrJwkSetUriIsMissing() {
        assertThatThrownBy(() -> securityConfig.jwtDecoder(null, "https://idp.example/certs", "mybooking-api", "mybooking-bff"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_SECURITY_ISSUER_URI");

        assertThatThrownBy(() -> securityConfig.jwtDecoder("https://idp.example/realms/mybooking", "", "mybooking-api", "mybooking-bff"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_SECURITY_JWK_SET_URI");
    }

    @Test
    @DisplayName("ApplicationContext fails fast when issuer-uri or jwk-set-uri is unset")
    void applicationContextShouldFailFastOnMissingJwksConfig() {
        new ApplicationContextRunner()
                .withUserConfiguration(SecurityConfig.class, CorsConfig.class)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseInstanceOf(IllegalStateException.class);
                });
    }

    @Test
    @DisplayName("Production ApplicationContext loads RS256 NimbusJwtDecoder cleanly and excludes TestSecurityConfig")
    void productionContextShouldLoadNimbusJwtDecoderAndExcludeTestSecurityConfig() {
        new ApplicationContextRunner()
                .withUserConfiguration(SecurityConfig.class, CorsConfig.class)
                .withPropertyValues(
                        "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://idp.mybooking.example/realms/mybooking",
                        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://idp.mybooking.example/realms/mybooking/protocol/openid-connect/certs",
                        "app.security.jwt.expected-audience=mybooking-api",
                        "app.security.jwt.expected-azp=mybooking-bff"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JwtDecoder.class);
                    assertThat(context.getBean(JwtDecoder.class)).isInstanceOf(NimbusJwtDecoder.class);
                    assertThat(context).hasSingleBean(JwtAuthenticationConverter.class);
                    assertThat(context).doesNotHaveBean(TestSecurityConfig.class);
                });
    }
}
