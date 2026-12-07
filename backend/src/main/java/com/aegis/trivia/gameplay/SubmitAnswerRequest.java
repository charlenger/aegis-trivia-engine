package com.aegis.trivia.gameplay;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitAnswerRequest(
        @NotBlank @Size(min = 10, max = 256) String roundToken,
        @Min(0) @Max(3) int selectedOptionIndex) {}
