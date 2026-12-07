package com.aegis.trivia.stats;

import java.util.List;

public record UserStatsResponse(
        String displayName,
        int totalAttempts,
        int totalQuestionsAnswered,
        double accuracyPercent,
        double averageScore,
        List<QuizReplayStat> quizHistory) {

    public UserStatsResponse {
        quizHistory = List.copyOf(quizHistory);
    }
}
