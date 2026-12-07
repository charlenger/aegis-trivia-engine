package com.aegis.trivia.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configures explicit CORS allowlists from {@link AegisProperties} (never wildcard {@code *}).
 */
@Configuration
@EnableConfigurationProperties(AegisProperties.class)
public class CorsConfig implements WebMvcConfigurer {

    private final AegisProperties properties;

    public CorsConfig(AegisProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(@NonNull CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(properties.corsAllowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Content-Type", "Authorization", "X-Aegis-User", "X-Correlation-Id")
                .maxAge(3600);
    }
}
