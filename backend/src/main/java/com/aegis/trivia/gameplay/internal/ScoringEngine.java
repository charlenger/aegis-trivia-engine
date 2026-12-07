package com.aegis.trivia.gameplay.internal;

import com.aegis.trivia.gameplay.LifelineType;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Pure server-authoritative scoring engine implementing {@code docs/domain-spec.md} Section 3.
 */
@Component
class ScoringEngine {

    static final int BASE_POINTS = 100;
    static final int MAX_SPEED_BONUS = 50;
    static final int MINIMUM_CORRECT_FLOOR = 10;
    static final double MAX_PENALTY_RATIO = 0.85;

    int calculateScore(boolean correct, boolean timedOut, long elapsedMs, long ttlMs, Set<LifelineType> lifelinesUsed) {
        if (!correct || timedOut) {
            return 0;
        }
        long clampedRemaining = Math.max(0L, ttlMs - Math.max(0L, elapsedMs));
        int speedBonus = ttlMs > 0 ? (int) Math.floor((MAX_SPEED_BONUS * (double) clampedRemaining) / ttlMs) : 0;
        int rawScore = BASE_POINTS + speedBonus;

        double totalPenaltyPercent = lifelinesUsed.stream()
                .mapToInt(LifelineType::penaltyPercent)
                .sum() / 100.0;
        double cappedPenalty = Math.min(MAX_PENALTY_RATIO, totalPenaltyPercent);

        int penalized = (int) Math.floor(rawScore * (1.0 - cappedPenalty));
        return Math.max(MINIMUM_CORRECT_FLOOR, penalized);
    }
}
