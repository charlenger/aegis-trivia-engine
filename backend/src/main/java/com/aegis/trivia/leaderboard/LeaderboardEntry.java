package com.aegis.trivia.leaderboard;

import java.time.Instant;

public record LeaderboardEntry(
        int rank,
        String displayName,
        int totalScore,
        int correctCount,
        int totalQuestions,
        long totalElapsedMs,
        boolean creatorRun,
        Instant completedAt) {}
