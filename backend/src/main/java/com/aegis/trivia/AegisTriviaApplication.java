package com.aegis.trivia;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AegisTriviaApplication {

    public static void main(String[] args) {
        SpringApplication.run(AegisTriviaApplication.class, args);
    }
}
