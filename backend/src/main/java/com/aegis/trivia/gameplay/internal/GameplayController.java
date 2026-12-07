package com.aegis.trivia.gameplay.internal;

import com.aegis.trivia.gameplay.ActiveQuestionResponse;
import com.aegis.trivia.gameplay.AnswerEvaluationResponse;
import com.aegis.trivia.gameplay.AttemptSummary;
import com.aegis.trivia.gameplay.LifelineResponse;
import com.aegis.trivia.gameplay.LifelineType;
import com.aegis.trivia.gameplay.SubmitAnswerRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class GameplayController {

    private static final String DEFAULT_DEMO_USER = "Alex (Demo)";

    private final GameplayService gameplayService;

    GameplayController(GameplayService gameplayService) {
        this.gameplayService = gameplayService;
    }

    @PostMapping("/quizzes/{quizId}/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    AttemptSummary startAttempt(
            @PathVariable UUID quizId,
            @RequestHeader(value = "X-Aegis-User", required = false) String userHeader) {
        String displayName = resolveDisplayName(userHeader);
        return gameplayService.startAttempt(quizId, normalizeUserId(displayName), displayName);
    }

    @PostMapping("/attempts/{attemptId}/questions/{position}/start")
    ActiveQuestionResponse startQuestion(
            @PathVariable UUID attemptId,
            @PathVariable int position,
            @RequestHeader(value = "X-Aegis-User", required = false) String userHeader) {
        String userId = normalizeUserId(resolveDisplayName(userHeader));
        return gameplayService.startQuestion(attemptId, position, userId);
    }

    @PostMapping("/attempts/{attemptId}/questions/{position}/lifelines/{type}")
    LifelineResponse useLifeline(
            @PathVariable UUID attemptId,
            @PathVariable int position,
            @PathVariable LifelineType type,
            @RequestHeader(value = "X-Aegis-User", required = false) String userHeader) {
        String userId = normalizeUserId(resolveDisplayName(userHeader));
        return gameplayService.useLifeline(attemptId, position, type, userId);
    }

    @PostMapping("/attempts/{attemptId}/questions/{position}/answer")
    AnswerEvaluationResponse submitAnswer(
            @PathVariable UUID attemptId,
            @PathVariable int position,
            @RequestHeader(value = "X-Aegis-User", required = false) String userHeader,
            @Valid @RequestBody SubmitAnswerRequest request) {
        String userId = normalizeUserId(resolveDisplayName(userHeader));
        return gameplayService.submitAnswer(attemptId, position, request, userId);
    }

    private static String resolveDisplayName(String header) {
        if (header == null || header.isBlank()) {
            return DEFAULT_DEMO_USER;
        }
        String trimmed = header.trim();
        return trimmed.length() > 40 ? trimmed.substring(0, 40) : trimmed;
    }

    private static String normalizeUserId(String displayName) {
        return displayName.toLowerCase().replaceAll("[^a-z0-9]+", "-");
    }
}
