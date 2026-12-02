package com.aegis.trivia.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Strongly typed, fail-fast configuration properties for the Aegis engine.
 * Spring Boot validates all constraints on startup and refuses to boot if any
 * security-critical parameter is missing or out of bounds.
 */
@Validated
@ConfigurationProperties(prefix = "aegis")
public record AegisProperties(
        @Min(5) @Max(300) int roundTtlSeconds,
        @Min(1) @Max(1000) int rateLimitRequestsPerMinute,
        @NotEmpty List<@NotBlank String> corsAllowedOrigins) {

    public AegisProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : List.copyOf(corsAllowedOrigins);
    }
}
