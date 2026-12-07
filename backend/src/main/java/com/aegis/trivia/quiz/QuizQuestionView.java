package com.aegis.trivia.quiz;

import java.util.List;
import java.util.UUID;

/**
 * Server-internal question projection exposed across the {@code quiz} module boundary
 * to {@code gameplay}. Never serialized directly to untrusted clients.
 */
public record QuizQuestionView(
        UUID questionId,
        int position,
        String prompt,
        List<String> options,
        int correctOptionIndex,
        String correctExplanation,
        List<String> optionRationales,
        String expertHint,
        String questionHash) {

    public QuizQuestionView {
        options = List.copyOf(options);
        optionRationales = List.copyOf(optionRationales);
    }
}
