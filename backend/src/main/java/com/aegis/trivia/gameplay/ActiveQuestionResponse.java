package com.aegis.trivia.gameplay;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Sanitized active question returned by the server on round start.
 * Deliberately omits correctOptionIndex, explanations, and expertHint (ADR-002).
 */
public record ActiveQuestionResponse(
        UUID attemptId,
        UUID questionId,
        int position,
        int totalQuestions,
        String prompt,
        List<String> options,
        int ttlSeconds,
        Instant expiresAt,
        String roundToken) {

    public ActiveQuestionResponse {
        options = List.copyOf(options);
    }
}
