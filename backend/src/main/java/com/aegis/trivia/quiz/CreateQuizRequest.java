package com.aegis.trivia.quiz;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Inbound request to persist an immutable quiz and mint a shareable challenge code.
 */
public record CreateQuizRequest(
        @NotBlank @Size(min = 2, max = 120) String topic,
        @NotNull Difficulty difficulty,
        @NotNull @Size(min = 3, max = 20) List<@Valid QuestionDraft> questions) {

    public CreateQuizRequest {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }
}
