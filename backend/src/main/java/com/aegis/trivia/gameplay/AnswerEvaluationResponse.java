package com.aegis.trivia.gameplay;

import java.util.List;

public record AnswerEvaluationResponse(
        int position,
        int selectedOptionIndex,
        int correctOptionIndex,
        boolean correct,
        boolean timedOut,
        long elapsedMs,
        int scoreAwarded,
        int cumulativeScore,
        List<LifelineType> lifelinesUsed,
        String correctExplanation,
        List<String> optionRationales,
        boolean attemptCompleted) {

    public AnswerEvaluationResponse {
        lifelinesUsed = List.copyOf(lifelinesUsed);
        optionRationales = List.copyOf(optionRationales);
    }
}
