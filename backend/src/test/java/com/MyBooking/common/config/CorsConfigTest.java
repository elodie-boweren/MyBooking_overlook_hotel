package com.MyBooking.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorsConfigTest {

    @Test
    void rejectsWildcardOriginPatternsFailClosed() {
        assertThatThrownBy(() -> new CorsConfig(List.of("https://*.vercel.app")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Wildcard CORS origin is forbidden");

        assertThatThrownBy(() -> new CorsConfig(List.of("*")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Wildcard CORS origin is forbidden");
    }

    @Test
    void defaultsToEmptyOriginListAndExplicitHeadersForBffProduction() {
        CorsConfig config = new CorsConfig(List.of());
        CorsConfigurationSource source = config.corsConfigurationSource();
        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/rooms"));

        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins()).isEmpty();
        assertThat(cors.getAllowedOriginPatterns()).isNull();
        assertThat(cors.getAllowCredentials()).isFalse();
        assertThat(cors.getAllowedHeaders()).doesNotContain("*");
        assertThat(cors.getAllowedHeaders()).contains("Authorization", "Content-Type", "X-Request-Id");
    }

    @Test
    void allowsExplicitNonWildcardDevOriginsWhenConfigured() {
        CorsConfig config = new CorsConfig(List.of("http://localhost:3000"));
        CorsConfigurationSource source = config.corsConfigurationSource();
        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/rooms"));

        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins()).containsExactly("http://localhost:3000");
    }
}
