package com.aegis.trivia.quiz;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public module port for the {@code quiz} bounded context.
 * Implemented in-memory for Demo 1 and swapped to PostgreSQL/JPA in Demo 3 without
 * altering downstream modules or HTTP contracts.
 */
public interface QuizCatalog {

    QuizSummary createQuiz(String userId, String displayName, CreateQuizRequest request);

    Optional<QuizSummary> findByShareCode(String shareCode);

    Optional<QuizSummary> findSummaryById(UUID quizId);

    Optional<QuizSnapshot> findSnapshotById(UUID quizId);

    List<QuizSummary> listAll();
}
