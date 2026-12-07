package com.aegis.trivia.stats;

import java.time.Instant;
import java.util.UUID;

public record QuizReplayStat(
        UUID quizId,
        String shareCode,
        String topic,
        int attemptsCount,
        int bestScore,
        long fastestElapsedMs,
        Instant lastPlayedAt) {}
