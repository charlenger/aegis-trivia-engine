package com.aegis.trivia.quiz;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Inbound LLM-generated question payload validated strictly at the API boundary (ADR-002).
 */
public record QuestionDraft(
        @NotBlank @Size(min = 5, max = 500) String prompt,
        @NotNull @Size(min = 4, max = 4) List<@NotBlank @Size(min = 1, max = 200) String> options,
        @Min(0) @Max(3) int correctOptionIndex,
        @NotBlank @Size(min = 5, max = 600) String correctExplanation,
        @NotNull @Size(min = 4, max = 4) List<@NotBlank @Size(min = 5, max = 300) String> optionRationales,
        @NotBlank @Size(min = 5, max = 300) String expertHint) {

    public QuestionDraft {
        options = options == null ? List.of() : List.copyOf(options);
        optionRationales = optionRationales == null ? List.of() : List.copyOf(optionRationales);
    }
}
