package com.aegis.trivia.leaderboard.internal;

import com.aegis.trivia.config.ApiException;
import com.aegis.trivia.gameplay.AttestationTier;
import com.aegis.trivia.gameplay.QuizAttemptCompletedEvent;
import com.aegis.trivia.leaderboard.LeaderboardEntry;
import com.aegis.trivia.leaderboard.QuizLeaderboardResponse;
import com.aegis.trivia.quiz.QuizCatalog;
import com.aegis.trivia.quiz.QuizSummary;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * Eventually consistent CQRS read-model projection for per-quiz leaderboards (ADR-005).
 * Consumes {@link QuizAttemptCompletedEvent} idempotently (deduplicated by {@code eventId})
 * and ranks ONLY verified first blind attempts ({@code attemptNumber == 1}).
 */
@Service
class LeaderboardProjectionService {

    private static final UUID SEED_ZERO_TRUST_QUIZ_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID SEED_JAVA25_QUIZ_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private final QuizCatalog quizCatalog;
    private final Set<UUID> processedEventIds = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Map<String, RawStanding>> standingsByQuiz = new ConcurrentHashMap<>();

    LeaderboardProjectionService(QuizCatalog quizCatalog) {
        this.quizCatalog = quizCatalog;
        seedDemoStandings();
    }

    @EventListener
    void onAttemptCompleted(QuizAttemptCompletedEvent event) {
        if (!processedEventIds.add(event.eventId())) {
            return; // Idempotent consumer guard
        }
        if (event.attestationTier() != AttestationTier.VERIFIED || event.attemptNumber() != 1) {
            return; // First-run verified fairness rule (docs/domain-spec.md)
        }
        standingsByQuiz
                .computeIfAbsent(event.quizId(), id -> new ConcurrentHashMap<>())
                .putIfAbsent(event.userId(), new RawStanding(
                        event.displayName(),
                        event.totalScore(),
                        event.correctCount(),
                        event.totalQuestions(),
                        event.totalElapsedMs(),
                        event.creatorRun(),
                        event.completedAt()));
    }

    QuizLeaderboardResponse getLeaderboard(UUID quizId) {
        QuizSummary summary = quizCatalog.findSummaryById(quizId)
                .orElseThrow(() -> ApiException.notFound("Quiz '" + quizId + "' was not found."));

        Map<String, RawStanding> quizStandings = standingsByQuiz.getOrDefault(quizId, Map.of());
        List<RawStanding> sorted = quizStandings.values().stream()
                .sorted(Comparator.comparingInt(RawStanding::totalScore).reversed()
                        .thenComparingLong(RawStanding::totalElapsedMs)
                        .thenComparing(RawStanding::completedAt))
                .toList();

        List<LeaderboardEntry> entries = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            RawStanding raw = sorted.get(i);
            entries.add(new LeaderboardEntry(
                    i + 1,
                    raw.displayName(),
                    raw.totalScore(),
                    raw.correctCount(),
                    raw.totalQuestions(),
                    raw.totalElapsedMs(),
                    raw.creatorRun(),
                    raw.completedAt()));
        }

        return new QuizLeaderboardResponse(summary.quizId(), summary.shareCode(), summary.topic(), entries);
    }

    private void seedDemoStandings() {
        Map<String, RawStanding> zt = new ConcurrentHashMap<>();
        zt.put("seed-maya", new RawStanding(
                "Maya Chen", 528, 4, 4, 24100L, true, Instant.parse("2026-12-06T10:15:00Z")));
        zt.put("seed-priya", new RawStanding(
                "Priya Nair", 482, 4, 4, 31400L, false, Instant.parse("2026-12-06T11:02:00Z")));
        zt.put("seed-marco", new RawStanding(
                "Marco Bianchi", 345, 3, 4, 39800L, false, Instant.parse("2026-12-06T13:45:00Z")));
        standingsByQuiz.put(SEED_ZERO_TRUST_QUIZ_ID, zt);

        Map<String, RawStanding> jv = new ConcurrentHashMap<>();
        jv.put("seed-luca", new RawStanding(
                "Luca Rossi", 402, 3, 3, 19500L, true, Instant.parse("2026-12-06T12:40:00Z")));
        jv.put("seed-elena", new RawStanding(
                "Elena Novak", 361, 3, 3, 27800L, false, Instant.parse("2026-12-06T14:10:00Z")));
        standingsByQuiz.put(SEED_JAVA25_QUIZ_ID, jv);
    }

    private record RawStanding(
            String displayName,
            int totalScore,
            int correctCount,
            int totalQuestions,
            long totalElapsedMs,
            boolean creatorRun,
            Instant completedAt) {}
}
