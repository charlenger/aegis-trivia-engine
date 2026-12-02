package com.aegis.trivia.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AegisPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class);

    @Configuration
    @EnableConfigurationProperties(AegisProperties.class)
    static class TestConfig {}

    @Test
    void bindsValidProperties() {
        contextRunner
                .withPropertyValues(
                        "aegis.round-ttl-seconds=30",
                        "aegis.rate-limit-requests-per-minute=60",
                        "aegis.cors-allowed-origins=http://localhost:5173,https://aegis.example.com")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AegisProperties props = context.getBean(AegisProperties.class);
                    assertThat(props.roundTtlSeconds()).isEqualTo(30);
                    assertThat(props.rateLimitRequestsPerMinute()).isEqualTo(60);
                    assertThat(props.corsAllowedOrigins())
                            .containsExactly("http://localhost:5173", "https://aegis.example.com");
                });
    }

    @Test
    void failsFastWhenRoundTtlIsOutOfBounds() {
        contextRunner
                .withPropertyValues(
                        "aegis.round-ttl-seconds=0",
                        "aegis.rate-limit-requests-per-minute=60",
                        "aegis.cors-allowed-origins=http://localhost:5173")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void failsFastWhenCorsOriginsAreEmpty() {
        contextRunner
                .withPropertyValues(
                        "aegis.round-ttl-seconds=30",
                        "aegis.rate-limit-requests-per-minute=60",
                        "aegis.cors-allowed-origins=")
                .run(context -> assertThat(context).hasFailed());
    }
}
