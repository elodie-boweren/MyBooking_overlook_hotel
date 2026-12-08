package com.MyBooking.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Hardened CORS configuration for the BFF deployment model (IDP-T12):
 *  - Rejects wildcard origins (`*`, `*.example.com`) fail-closed at startup.
 *  - Defaults to an empty allowlist in production (all browser traffic is
 *    same-origin via the Next.js BFF `/api/bff/**` proxy).
 *  - Explicit dev origins may be configured via `app.cors.allowed-origins`.
 */
@Configuration
public class CorsConfig {

    private final List<String> allowedOrigins;

    public CorsConfig(
            @Value("${app.cors.allowed-origins:}") List<String> configuredOrigins) {
        this.allowedOrigins = configuredOrigins == null
                ? List.of()
                : configuredOrigins.stream()
                        .map(String::trim)
                        .filter(origin -> !origin.isEmpty())
                        .collect(Collectors.toUnmodifiableList());

        for (String origin : this.allowedOrigins) {
            if (origin.contains("*")) {
                throw new IllegalStateException(
                        "Wildcard CORS origin is forbidden in CorsConfig: " + origin);
            }
        }
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList(
                "Authorization",
                "Content-Type",
                "Accept",
                "Accept-Language",
                "X-Request-Id"
        ));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
