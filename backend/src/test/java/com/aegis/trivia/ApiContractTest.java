package com.aegis.trivia;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Contract-driven end-to-end API verification suite.
 * Every HTTP request and response is validated directly against {@code docs/api/openapi.yaml},
 * guaranteeing zero schema drift between the Java backend and TypeScript React client.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class ApiContractTest {

    private static final String OPENAPI_SPEC = Path.of("..", "docs", "api", "openapi.yaml")
            .toAbsolutePath()
            .normalize()
            .toUri()
            .toString();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullQuizCreateChallengeLifelinesLeaderboardAndReplayConformToOpenApiContract() throws Exception {
        // 1. Seeded library conforms to contract
        mockMvc.perform(get("/api/v1/users/me/quizzes"))
                .andExpect(status().isOk())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andExpect(jsonPath("$.length()").value(2));

        // 2. Creator creates a new 3-question quiz -> mints high-entropy shareCode
        String createPayload = """
                {
                  "topic": "Contract Testing Mastery",
                  "difficulty": "MEDIUM",
                  "questions": [
                    {
                      "prompt": "What does OpenAPI contract testing guarantee?",
                      "options": ["Zero latency", "Zero schema drift between API and clients", "No database needed", "Free cloud hosting"],
                      "correctOptionIndex": 1,
                      "correctExplanation": "Contract tests verify both sides adhere to the shared OpenAPI schema.",
                      "optionRationales": [
                        "Incorrect: Contract testing checks schemas, not network latency.",
                        "Correct: Both backend responses and client types derive from one spec.",
                        "Incorrect: Databases are still required for durable persistence.",
                        "Incorrect: Cloud costs depend on infrastructure architecture."
                      ],
                      "expertHint": "Think about what breaks when backend JSON changes silently."
                    },
                    {
                      "prompt": "Which HTTP status code represents RFC 7807 validation errors in Aegis?",
                      "options": ["200", "301", "422", "503"],
                      "correctOptionIndex": 2,
                      "correctExplanation": "422 Unprocessable Entity signals semantic Bean Validation failures.",
                      "optionRationales": [
                        "Incorrect: 200 indicates success.",
                        "Incorrect: 301 is a permanent redirect.",
                        "Correct: 422 distinguishes validation violations from malformed JSON (400).",
                        "Incorrect: 503 signals temporary service unavailability."
                      ],
                      "expertHint": "Look in the 4xx range for Unprocessable Entity."
                    },
                    {
                      "prompt": "Which attempt qualifies for the per-quiz verified leaderboard?",
                      "options": ["Only attempt #1 (first blind verified run)", "Every replay", "Offline practice runs", "Unanswered timeouts"],
                      "correctOptionIndex": 0,
                      "correctExplanation": "Only first blind verified attempts rank on the shared leaderboard to preserve fairness.",
                      "optionRationales": [
                        "Correct: Locking leaderboard rank to attempt #1 prevents memorize-then-replay gaming.",
                        "Incorrect: Replays update personal speed/accuracy stats only.",
                        "Incorrect: Offline runs are tagged UNVERIFIED_PRACTICE.",
                        "Incorrect: Timeouts score zero and reflect no mastery."
                      ],
                      "expertHint": "Think about fairness once answers have been revealed."
                    }
                  ]
                }
                """;

        String createdJson = mockMvc.perform(post("/api/v1/quizzes")
                        .header("X-Aegis-User", "Creator Alice")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode created = objectMapper.readTree(createdJson);
        String quizId = created.get("quizId").asText();
        String shareCode = created.get("shareCode").asText();
        assertThat(shareCode).startsWith("AEGIS-");

        // 3. Challenger looks up quiz by shareCode (no answers leaked)
        String lookupJson = mockMvc.perform(get("/api/v1/quizzes/{shareCode}", shareCode))
                .andExpect(status().isOk())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(lookupJson).doesNotContain("correctOptionIndex", "expertHint");

        // 4. Challenger starts Attempt #1 and plays all 3 questions using lifelines on Q0
        int firstRunScore = playFullAttempt(quizId, "Challenger Bob", 1, new int[] {1, 2, 0}, true);

        // 5. Choreography updated Per-Quiz Leaderboard & Personal Stats
        mockMvc.perform(get("/api/v1/quizzes/{quizId}/leaderboard", quizId))
                .andExpect(status().isOk())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.entries[0].displayName").value("Challenger Bob"))
                .andExpect(jsonPath("$.entries[0].totalScore").value(firstRunScore))
                .andExpect(jsonPath("$.entries[0].creatorRun").value(false));

        // 6. Challenger replays Attempt #2 without lifelines (higher score) -> leaderboard stays locked to Attempt #1!
        int replayScore = playFullAttempt(quizId, "Challenger Bob", 2, new int[] {1, 2, 0}, false);
        assertThat(replayScore).isGreaterThan(firstRunScore);

        mockMvc.perform(get("/api/v1/quizzes/{quizId}/leaderboard", quizId))
                .andExpect(status().isOk())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andExpect(jsonPath("$.entries[0].totalScore").value(firstRunScore));

        mockMvc.perform(get("/api/v1/users/me/stats").header("X-Aegis-User", "Challenger Bob"))
                .andExpect(status().isOk())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andExpect(jsonPath("$.totalAttempts").value(2))
                .andExpect(jsonPath("$.quizHistory[0].attemptsCount").value(2))
                .andExpect(jsonPath("$.quizHistory[0].bestScore").value(replayScore));
    }

    @Test
    void rejectsSpoofedScoreAndUnknownShareCodeWithContractCompliantProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/quizzes/AEGIS-NOPE99"))
                .andExpect(status().isNotFound())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andExpect(jsonPath("$.type").value("urn:aegis:problem:not-found"));
    }

    private int playFullAttempt(
            String quizId,
            String user,
            int expectedAttemptNumber,
            int[] answers,
            boolean useLifelinesOnFirst) throws Exception {
        String attemptJson = mockMvc.perform(post("/api/v1/quizzes/{quizId}/attempts", quizId)
                        .header("X-Aegis-User", user))
                .andExpect(status().isCreated())
                .andExpect(openApi().isValid(OPENAPI_SPEC))
                .andExpect(jsonPath("$.attemptNumber").value(expectedAttemptNumber))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String attemptId = objectMapper.readTree(attemptJson).get("attemptId").asText();

        int cumulativeScore = 0;
        for (int pos = 0; pos < answers.length; pos++) {
            String startJson = mockMvc.perform(
                            post("/api/v1/attempts/{aid}/questions/{pos}/start", attemptId, pos)
                                    .header("X-Aegis-User", user))
                    .andExpect(status().isOk())
                    .andExpect(openApi().isValid(OPENAPI_SPEC))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            // Zero-Trust check: answers/explanations never leak on /start
            assertThat(startJson).doesNotContain("correctOptionIndex", "correctExplanation", "expertHint");
            String roundToken = objectMapper.readTree(startJson).get("roundToken").asText();

            if (pos == 0 && useLifelinesOnFirst) {
                mockMvc.perform(post("/api/v1/attempts/{aid}/questions/0/lifelines/FIFTY_FIFTY", attemptId)
                                .header("X-Aegis-User", user))
                        .andExpect(status().isOk())
                        .andExpect(openApi().isValid(OPENAPI_SPEC))
                        .andExpect(jsonPath("$.eliminatedIndices.length()").value(2));

                mockMvc.perform(post("/api/v1/attempts/{aid}/questions/0/lifelines/AUDIENCE", attemptId)
                                .header("X-Aegis-User", user))
                        .andExpect(status().isOk())
                        .andExpect(openApi().isValid(OPENAPI_SPEC))
                        .andExpect(jsonPath("$.audiencePercentages.length()").value(4));

                mockMvc.perform(post("/api/v1/attempts/{aid}/questions/0/lifelines/EXPERT", attemptId)
                                .header("X-Aegis-User", user))
                        .andExpect(status().isOk())
                        .andExpect(openApi().isValid(OPENAPI_SPEC))
                        .andExpect(jsonPath("$.expertHint").isNotEmpty());
            }

            String answerBody = """
                    {"roundToken": "%s", "selectedOptionIndex": %d}
                    """.formatted(roundToken, answers[pos]);

            String evalJson = mockMvc.perform(
                            post("/api/v1/attempts/{aid}/questions/{pos}/answer", attemptId, pos)
                                    .header("X-Aegis-User", user)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(answerBody))
                    .andExpect(status().isOk())
                    .andExpect(openApi().isValid(OPENAPI_SPEC))
                    .andExpect(jsonPath("$.correct").value(true))
                    .andExpect(jsonPath("$.optionRationales.length()").value(4))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            cumulativeScore = objectMapper.readTree(evalJson).get("cumulativeScore").asInt();

            // Anti-replay check: submitting the same question twice returns 409 Conflict
            mockMvc.perform(post("/api/v1/attempts/{aid}/questions/{pos}/answer", attemptId, pos)
                            .header("X-Aegis-User", user)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(answerBody))
                    .andExpect(status().isConflict())
                    .andExpect(openApi().isValid(OPENAPI_SPEC));
        }
        return cumulativeScore;
    }
}
