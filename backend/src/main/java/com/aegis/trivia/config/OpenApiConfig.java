package com.aegis.trivia.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI aegisOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Aegis Trivia Engine API")
                        .version("v1")
                        .description("Zero-Trust server-authoritative API for verifiable timed assessments and spaced-repetition telemetry.")
                        .license(new License()
                                .name("Apache 2.0")
                                .url("https://www.apache.org/licenses/LICENSE-2.0")));
    }
}
