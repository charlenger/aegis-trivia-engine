package com.aegis.trivia.gameplay.internal;

import com.aegis.trivia.config.AegisProperties;
import com.aegis.trivia.config.ApiException;
import com.aegis.trivia.gameplay.ActiveQuestionResponse;
import com.aegis.trivia.gameplay.AnswerEvaluationResponse;
import com.aegis.trivia.gameplay.AttemptSummary;
import com.aegis.trivia.gameplay.AttestationTier;
import com.aegis.trivia.gameplay.LifelineResponse;
import com.aegis.trivia.gameplay.LifelineType;
import com.aegis.trivia.gameplay.QuizAttemptCompletedEvent;
import com.aegis.trivia.gameplay.SubmitAnswerRequest;
import com.aegis.trivia.quiz.Difficulty;
import com.aegis.trivia.quiz.QuizCatalog;
import com.aegis.trivia.quiz.QuizQuestionView;
import com.aegis.trivia.quiz.QuizSnapshot;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Server-authoritative gameplay coordinator (Demo 1 in-memory TTL store mimicking Redis GETDEL).
 * Publishes {@link QuizAttemptCompletedEvent} via choreography when an attempt completes.
 */
@Service
class GameplayService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final QuizCatalog quizCatalog;
    private final AegisProperties properties;
    private final ScoringEngine scoringEngine;
    private final RoundTokenService roundTokenService;
    private final ApplicationEventPublisher eventPublisher;

    private final Map<UUID, AttemptState> attempts = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> attemptCounters = new ConcurrentHashMap<>();
    private final Map<String, ActiveRoundState> activeRounds = new ConcurrentHashMap<>();

    GameplayService(
            QuizCatalog quizCatalog,
            AegisProperties properties,
            ScoringEngine scoringEngine,
            RoundTokenService roundTokenService,
            ApplicationEventPublisher eventPublisher) {
        this.quizCatalog = quizCatalog;
        this.properties = properties;
        this.scoringEngine = scoringEngine;
        this.roundTokenService = roundTokenService;
        this.eventPublisher = eventPublisher;
    }

    AttemptSummary startAttempt(UUID quizId, String userId, String displayName) {
        QuizSnapshot snapshot = quizCatalog.findSnapshotById(quizId)
                .orElseThrow(() -> ApiException.notFound("Quiz '" + quizId + "' was not found."));

        String counterKey = userId + ":" + quizId;
        int attemptNumber = attemptCounters
                .computeIfAbsent(counterKey, k -> new AtomicInteger(0))
                .incrementAndGet();

        UUID attemptId = UUID.randomUUID();
        Instant now = Instant.now();
        boolean creatorRun = snapshot.creatorUserId().equals(userId);

        AttemptSummary summary = new AttemptSummary(
                attemptId,
                snapshot.summary().quizId(),
                snapshot.summary().shareCode(),
                snapshot.summary().topic(),
                snapshot.summary().difficulty(),
                snapshot.summary().questionCount(),
                attemptNumber,
                AttestationTier.VERIFIED,
                creatorRun,
                now);

        attempts.put(attemptId, new AttemptState(summary, snapshot, userId, displayName));
        return summary;
    }

    ActiveQuestionResponse startQuestion(UUID attemptId, int position, String userId) {
        AttemptState state = requireAttemptForUser(attemptId, userId);
        QuizQuestionView question = requireQuestion(state, position);

        if (state.answeredPositions.contains(position)) {
            throw ApiException.conflict("Question at position " + position + " was already answered.");
        }

        String roundKey = roundKey(attemptId, position);
        Instant now = Instant.now();
        int ttlSeconds = properties.roundTtlSeconds();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        ActiveRoundState existing = activeRounds.get(roundKey);
        if (existing != null && now.isBefore(existing.expiresAt)) {
            return toActiveQuestionResponse(attemptId, state.snapshot.questions().size(), question, ttlSeconds, existing);
        }

        String token = roundTokenService.sign(userId, attemptId, question.questionId(), expiresAt.toEpochMilli());
        ActiveRoundState created = new ActiveRoundState(question, now, expiresAt, token);
        activeRounds.put(roundKey, created);
        return toActiveQuestionResponse(attemptId, state.snapshot.questions().size(), question, ttlSeconds, created);
    }

    LifelineResponse useLifeline(UUID attemptId, int position, LifelineType type, String userId) {
        AttemptState state = requireAttemptForUser(attemptId, userId);
        String roundKey = roundKey(attemptId, position);
        ActiveRoundState round = activeRounds.get(roundKey);
        if (round == null) {
            throw ApiException.conflict("Question " + position + " is not currently active.");
        }
        if (Instant.now().isAfter(round.expiresAt)) {
            activeRounds.remove(roundKey);
            throw ApiException.gone("Question timer expired; lifelines can no longer be invoked.");
        }

        synchronized (round) {
            if (!round.lifelinesUsed.add(type)) {
                throw ApiException.conflict("Lifeline " + type + " has already been used for this question.");
            }
            List<Integer> eliminated = null;
            List<Integer> audience = null;
            String hint = null;

            switch (type) {
                case FIFTY_FIFTY -> eliminated = pickTwoWrongIndices(round.question.correctOptionIndex());
                case AUDIENCE -> audience = simulateAudienceStats(
                        round.question.correctOptionIndex(),
                        state.snapshot.summary().difficulty());
                case EXPERT -> hint = round.question.expertHint();
            }

            return new LifelineResponse(
                    type,
                    type.penaltyPercent(),
                    List.copyOf(round.lifelinesUsed),
                    eliminated,
                    audience,
                    hint);
        }
    }

    AnswerEvaluationResponse submitAnswer(UUID attemptId, int position, SubmitAnswerRequest request, String userId) {
        AttemptState state = requireAttemptForUser(attemptId, userId);
        QuizQuestionView question = requireQuestion(state, position);

        String roundKey = roundKey(attemptId, position);
        // Atomic single-use removal mimics Redis GETDEL to block concurrent double-submit replays
        ActiveRoundState round = activeRounds.remove(roundKey);
        if (round == null) {
            throw ApiException.conflict("Question " + position + " is not active or was already answered.");
        }

        boolean validToken = roundTokenService.verify(
                request.roundToken(),
                userId,
                attemptId,
                question.questionId(),
                round.expiresAt.toEpochMilli());
        if (!validToken) {
            // Restore active round only if unexpired so forged token cannot kill a valid round
            if (Instant.now().isBefore(round.expiresAt)) {
                activeRounds.putIfAbsent(roundKey, round);
            }
            throw ApiException.badRequest("Invalid or mismatched roundToken.");
        }

        Instant now = Instant.now();
        long ttlMs = Math.max(1L, round.expiresAt.toEpochMilli() - round.startedAt.toEpochMilli());
        long elapsedMs = Math.max(0L, now.toEpochMilli() - round.startedAt.toEpochMilli());
        boolean timedOut = now.isAfter(round.expiresAt);
        boolean correct = !timedOut && request.selectedOptionIndex() == question.correctOptionIndex();

        Set<LifelineType> usedLifelines;
        synchronized (round) {
            usedLifelines = EnumSet.copyOf(round.lifelinesUsed.isEmpty()
                    ? EnumSet.noneOf(LifelineType.class)
                    : round.lifelinesUsed);
        }

        int scoreAwarded = scoringEngine.calculateScore(correct, timedOut, elapsedMs, ttlMs, usedLifelines);

        boolean attemptCompleted;
        int cumulativeScore;
        QuizAttemptCompletedEvent completionEvent = null;

        synchronized (state) {
            state.answeredPositions.add(position);
            state.totalScore += scoreAwarded;
            state.totalElapsedMs += Math.min(elapsedMs, ttlMs);
            if (correct) {
                state.correctCount++;
            }
            cumulativeScore = state.totalScore;
            attemptCompleted = state.answeredPositions.size() >= state.snapshot.questions().size();
            if (attemptCompleted && !state.completedEventPublished) {
                state.completedEventPublished = true;
                completionEvent = new QuizAttemptCompletedEvent(
                        UUID.randomUUID(),
                        attemptId,
                        state.summary.quizId(),
                        state.summary.shareCode(),
                        state.summary.topic(),
                        state.userId,
                        state.displayName,
                        state.summary.attemptNumber(),
                        state.summary.attestationTier(),
                        state.summary.creatorRun(),
                        state.totalScore,
                        state.correctCount,
                        state.snapshot.questions().size(),
                        state.totalElapsedMs,
                        now);
            }
        }

        if (completionEvent != null) {
            eventPublisher.publishEvent(completionEvent);
        }

        return new AnswerEvaluationResponse(
                position,
                request.selectedOptionIndex(),
                question.correctOptionIndex(),
                correct,
                timedOut,
                Math.min(elapsedMs, ttlMs),
                scoreAwarded,
                cumulativeScore,
                List.copyOf(usedLifelines),
                question.correctExplanation(),
                question.optionRationales(),
                attemptCompleted);
    }

    private AttemptState requireAttemptForUser(UUID attemptId, String userId) {
        AttemptState state = attempts.get(attemptId);
        if (state == null || !state.userId.equals(userId)) {
            throw ApiException.notFound("Attempt '" + attemptId + "' was not found.");
        }
        return state;
    }

    private static QuizQuestionView requireQuestion(AttemptState state, int position) {
        List<QuizQuestionView> questions = state.snapshot.questions();
        if (position < 0 || position >= questions.size()) {
            throw ApiException.notFound("Question position " + position + " is out of range.");
        }
        return questions.get(position);
    }

    private static ActiveQuestionResponse toActiveQuestionResponse(
            UUID attemptId,
            int totalQuestions,
            QuizQuestionView question,
            int ttlSeconds,
            ActiveRoundState round) {
        return new ActiveQuestionResponse(
                attemptId,
                question.questionId(),
                question.position(),
                totalQuestions,
                question.prompt(),
                question.options(),
                ttlSeconds,
                round.expiresAt,
                round.roundToken);
    }

    private static List<Integer> pickTwoWrongIndices(int correctIndex) {
        List<Integer> wrong = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            if (i != correctIndex) {
                wrong.add(i);
            }
        }
        Collections.shuffle(wrong, RANDOM);
        List<Integer> selected = new ArrayList<>(wrong.subList(0, 2));
        Collections.sort(selected);
        return selected;
    }

    private static List<Integer> simulateAudienceStats(int correctIndex, Difficulty difficulty) {
        int correctWeight = switch (difficulty) {
            case EASY -> 68 + RANDOM.nextInt(15);
            case MEDIUM -> 52 + RANDOM.nextInt(16);
            case HARD -> 38 + RANDOM.nextInt(16);
        };
        int remaining = 100 - correctWeight;
        int w1 = RANDOM.nextInt(remaining + 1);
        int w2 = RANDOM.nextInt(remaining - w1 + 1);
        int w3 = remaining - w1 - w2;
        List<Integer> wrongShares = new ArrayList<>(List.of(w1, w2, w3));
        Collections.shuffle(wrongShares, RANDOM);

        List<Integer> result = new ArrayList<>(4);
        int wrongCursor = 0;
        for (int i = 0; i < 4; i++) {
            if (i == correctIndex) {
                result.add(correctWeight);
            } else {
                result.add(wrongShares.get(wrongCursor++));
            }
        }
        return result;
    }

    private static String roundKey(UUID attemptId, int position) {
        return attemptId + ":" + position;
    }

    private static final class AttemptState {
        final AttemptSummary summary;
        final QuizSnapshot snapshot;
        final String userId;
        final String displayName;
        final Set<Integer> answeredPositions = ConcurrentHashMap.newKeySet();
        int totalScore;
        int correctCount;
        long totalElapsedMs;
        boolean completedEventPublished;

        AttemptState(AttemptSummary summary, QuizSnapshot snapshot, String userId, String displayName) {
            this.summary = summary;
            this.snapshot = snapshot;
            this.userId = userId;
            this.displayName = displayName;
        }
    }

    private static final class ActiveRoundState {
        final QuizQuestionView question;
        final Instant startedAt;
        final Instant expiresAt;
        final String roundToken;
        final Set<LifelineType> lifelinesUsed = EnumSet.noneOf(LifelineType.class);

        ActiveRoundState(QuizQuestionView question, Instant startedAt, Instant expiresAt, String roundToken) {
            this.question = question;
            this.startedAt = startedAt;
            this.expiresAt = expiresAt;
            this.roundToken = roundToken;
        }
    }
}
