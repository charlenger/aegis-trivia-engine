package com.aegis.trivia.gameplay.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.aegis.trivia.gameplay.LifelineType;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ScoringEngineTest {

    private final ScoringEngine engine = new ScoringEngine();

    @Test
    void returnsZeroForWrongOrTimedOutAnswers() {
        assertThat(engine.calculateScore(false, false, 3_000, 30_000, Set.of())).isZero();
        assertThat(engine.calculateScore(true, true, 31_000, 30_000, Set.of())).isZero();
    }

    @Test
    void awardsBasePlusProportionalSpeedBonusWithoutLifelines() {
        // Halfway through 30s TTL: 100 base + floor(50 * 0.5) = 125
        int score = engine.calculateScore(true, false, 15_000, 30_000, Set.of());
        assertThat(score).isEqualTo(125);
    }

    @Test
    void appliesDomainSpecLifelinePenaltiesAndEnforcesMinimumFloor() {
        // Worked example from docs/domain-spec.md: raw=125, FIFTY_FIFTY (-25%) + EXPERT (-35%) = 60% penalty -> 50
        int workedExample = engine.calculateScore(
                true, false, 15_000, 30_000, EnumSet.of(LifelineType.FIFTY_FIFTY, LifelineType.EXPERT));
        assertThat(workedExample).isEqualTo(50);

        // All 3 lifelines (-85% penalty) at slow speed (raw=100): floor(100 * 0.15) = 15 >= 10 floor
        int allThree = engine.calculateScore(
                true, false, 30_000, 30_000, EnumSet.allOf(LifelineType.class));
        assertThat(allThree).isEqualTo(15);
    }
}
