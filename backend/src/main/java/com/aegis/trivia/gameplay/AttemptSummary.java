package com.aegis.trivia.gameplay;

import com.aegis.trivia.quiz.Difficulty;
import java.time.Instant;
import java.util.UUID;

public record AttemptSummary(
        UUID attemptId,
        UUID quizId,
        String shareCode,
        String topic,
        Difficulty difficulty,
        int questionCount,
        int attemptNumber,
        AttestationTier attestationTier,
        boolean creatorRun,
        Instant startedAt) {}
