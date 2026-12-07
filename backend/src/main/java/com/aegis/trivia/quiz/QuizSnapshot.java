package com.aegis.trivia.quiz;

import java.util.List;

/**
 * Immutable quiz aggregate snapshot shared with {@code gameplay} for authoritative evaluation.
 */
public record QuizSnapshot(
        QuizSummary summary,
        String creatorUserId,
        List<QuizQuestionView> questions) {

    public QuizSnapshot {
        questions = List.copyOf(questions);
    }
}
