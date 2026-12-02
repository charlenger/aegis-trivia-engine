package com.aegis.trivia.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;

@JsonTest
class JacksonFailClosedTest {

    @Autowired
    private ObjectMapper objectMapper;

    record SampleAnswerSubmission(String roundId, int selectedOptionIndex) {}

    @Test
    void acceptsValidKnownFields() throws Exception {
        String payload = """
                {"roundId": "rnd-123", "selectedOptionIndex": 2}
                """;

        SampleAnswerSubmission parsed = objectMapper.readValue(payload, SampleAnswerSubmission.class);

        assertThat(parsed.roundId()).isEqualTo("rnd-123");
        assertThat(parsed.selectedOptionIndex()).isEqualTo(2);
    }

    @Test
    void rejectsUnexpectedSpoofedScoreField() {
        String spoofedPayload = """
                {"roundId": "rnd-123", "selectedOptionIndex": 2, "score": 99999}
                """;

        assertThatThrownBy(() -> objectMapper.readValue(spoofedPayload, SampleAnswerSubmission.class))
                .isInstanceOf(UnrecognizedPropertyException.class)
                .hasMessageContaining("score");
    }
}
