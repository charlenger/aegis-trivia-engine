package com.aegis.trivia;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Architectural fitness function (ADR-005).
 * Enforces acyclic bounded-module boundaries and strict public-API encapsulation
 * across {@code quiz}, {@code gameplay}, {@code leaderboard}, and {@code stats}
 * on every build.
 */
class ModularityArchitectureTest {

    @Test
    void verifiesModularStructureAndEnforcesAcyclicBoundaries() {
        ApplicationModules modules = ApplicationModules.of(AegisTriviaApplication.class);

        modules.verify();

        assertThat(modules.stream().map(m -> m.getIdentifier().toString()))
                .contains("config", "quiz", "gameplay", "leaderboard", "stats");
    }
}
