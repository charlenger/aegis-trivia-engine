package com.aegis.trivia.stats.internal;

import com.aegis.trivia.gameplay.QuizAttemptCompletedEvent;
import com.aegis.trivia.stats.QuizReplayStat;
import com.aegis.trivia.stats.UserStatsResponse;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * Eventually consistent CQRS read-model projection for personal mastery & replay statistics (ADR-005).
 */
@Service
class UserStatsProjectionService {

    private final Set<UUID> processedEventIds = ConcurrentHashMap.newKeySet();
    private final Map<String, UserAggregate> aggregatesByUser = new ConcurrentHashMap<>();

    @EventListener
    void onAttemptCompleted(QuizAttemptCompletedEvent event) {
        if (!processedEventIds.add(event.eventId())) {
            return; // Idempotent consumer guard
        }
        UserAggregate agg = aggregatesByUser.computeIfAbsent(
                event.userId(), id -> new UserAggregate(event.displayName()));
        synchronized (agg) {
            agg.displayName = event.displayName();
            agg.totalAttempts++;
            agg.totalQuestionsAnswered += event.totalQuestions();
            agg.totalCorrect += event.correctCount();
            agg.cumulativeScore += event.totalScore();

            agg.byQuiz.compute(event.quizId(), (quizId, existing) -> {
                if (existing == null) {
                    return new QuizReplayStat(
                            event.quizId(),
                            event.shareCode(),
                            event.topic(),
                            1,
                            event.totalScore(),
                            event.totalElapsedMs(),
                            event.completedAt());
                }
                return new QuizReplayStat(
                        existing.quizId(),
                        existing.shareCode(),
                        existing.topic(),
                        existing.attemptsCount() + 1,
                        Math.max(existing.bestScore(), event.totalScore()),
                        Math.min(existing.fastestElapsedMs(), event.totalElapsedMs()),
                        event.completedAt().isAfter(existing.lastPlayedAt())
                                ? event.completedAt()
                                : existing.lastPlayedAt());
            });
        }
    }

    UserStatsResponse getStatsForUser(String userId, String displayName) {
        UserAggregate agg = aggregatesByUser.get(userId);
        if (agg == null) {
            return new UserStatsResponse(displayName, 0, 0, 0.0, 0.0, List.of());
        }
        synchronized (agg) {
            double accuracy = agg.totalQuestionsAnswered == 0
                    ? 0.0
                    : Math.round((agg.totalCorrect * 1000.0) / agg.totalQuestionsAnswered) / 10.0;
            double avgScore = agg.totalAttempts == 0
                    ? 0.0
                    : Math.round((agg.cumulativeScore * 10.0) / agg.totalAttempts) / 10.0;
            List<QuizReplayStat> history = agg.byQuiz.values().stream()
                    .sorted(Comparator.comparing(QuizReplayStat::lastPlayedAt).reversed())
                    .toList();
            return new UserStatsResponse(
                    agg.displayName,
                    agg.totalAttempts,
                    agg.totalQuestionsAnswered,
                    accuracy,
                    avgScore,
                    history);
        }
    }

    private static final class UserAggregate {
        String displayName;
        int totalAttempts;
        int totalQuestionsAnswered;
        int totalCorrect;
        long cumulativeScore;
        final Map<UUID, QuizReplayStat> byQuiz = new ConcurrentHashMap<>();

        UserAggregate(String displayName) {
            this.displayName = displayName;
        }
    }
}
