package com.aegis.trivia.gameplay;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published by {@code gameplay} upon quiz attempt completion (ADR-005).
 * Consumed via choreography by {@code leaderboard} and {@code stats} read models.
 */
public record QuizAttemptCompletedEvent(
        UUID eventId,
        UUID attemptId,
        UUID quizId,
        String shareCode,
        String topic,
        String userId,
        String displayName,
        int attemptNumber,
        AttestationTier attestationTier,
        boolean creatorRun,
        int totalScore,
        int correctCount,
        int totalQuestions,
        long totalElapsedMs,
        Instant completedAt) {}
