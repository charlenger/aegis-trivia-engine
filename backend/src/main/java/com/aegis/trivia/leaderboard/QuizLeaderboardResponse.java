package com.aegis.trivia.leaderboard;

import java.util.List;
import java.util.UUID;

public record QuizLeaderboardResponse(
        UUID quizId,
        String shareCode,
        String topic,
        List<LeaderboardEntry> entries) {

    public QuizLeaderboardResponse {
        entries = List.copyOf(entries);
    }
}
