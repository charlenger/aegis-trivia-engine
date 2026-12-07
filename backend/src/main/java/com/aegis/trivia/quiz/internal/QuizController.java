package com.aegis.trivia.quiz.internal;

import com.aegis.trivia.config.ApiException;
import com.aegis.trivia.quiz.CreateQuizRequest;
import com.aegis.trivia.quiz.QuizCatalog;
import com.aegis.trivia.quiz.QuizSummary;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class QuizController {

    private static final String DEFAULT_DEMO_USER = "Alex (Demo)";

    private final QuizCatalog quizCatalog;

    QuizController(QuizCatalog quizCatalog) {
        this.quizCatalog = quizCatalog;
    }

    @PostMapping("/quizzes")
    @ResponseStatus(HttpStatus.CREATED)
    QuizSummary createQuiz(
            @RequestHeader(value = "X-Aegis-User", required = false) String userHeader,
            @Valid @RequestBody CreateQuizRequest request) {
        String displayName = resolveDisplayName(userHeader);
        String userId = normalizeUserId(displayName);
        return quizCatalog.createQuiz(userId, displayName, request);
    }

    @GetMapping("/quizzes/{shareCode}")
    QuizSummary getByShareCode(@PathVariable String shareCode) {
        return quizCatalog.findByShareCode(shareCode)
                .orElseThrow(() -> ApiException.notFound("No quiz found for share code '" + shareCode + "'."));
    }

    @GetMapping("/users/me/quizzes")
    List<QuizSummary> listMyQuizzes() {
        return quizCatalog.listAll();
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
