package com.aegis.trivia.quiz;

import java.time.Instant;
import java.util.UUID;

/**
 * Sanitized quiz metadata returned to clients. Never contains answers or explanations.
 */
public record QuizSummary(
        UUID quizId,
        String shareCode,
        String topic,
        Difficulty difficulty,
        int questionCount,
        String creatorDisplayName,
        String contentHash,
        Instant createdAt) {}
