package com.aegis.trivia.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.ProbeController.class)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.ProbeController.class})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    record SampleCommand(@NotBlank String topic, @Min(0) @Max(3) int optionIndex) {}

    @RestController
    static class ProbeController {
        @PostMapping("/test/validate")
        String validate(@Valid @RequestBody SampleCommand command) {
            return command.topic();
        }

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("FATAL: password authentication failed for user aegis_user");
        }
    }

    @Test
    void returnsRfc7807UnprocessableEntityWithSortedFieldViolations() throws Exception {
        String invalidPayload = """
                {"topic": "   ", "optionIndex": 9}
                """;

        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:aegis:problem:validation-failed"))
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.violations.length()").value(2))
                .andExpect(jsonPath("$.violations[0].field").value("optionIndex"))
                .andExpect(jsonPath("$.violations[1].field").value("topic"));
    }

    @Test
    void rejectsUnknownSpoofedPropertyWithoutLeakingJavaClassNames() throws Exception {
        String spoofedPayload = """
                {"topic": "Zero Trust", "optionIndex": 1, "score": 99999}
                """;

        String responseBody = mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spoofedPayload))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:aegis:problem:unknown-property"))
                .andExpect(jsonPath("$.property").value("score"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(responseBody).doesNotContain("com.aegis", "SampleCommand");
    }

    @Test
    void rejectsMalformedJsonCleanly() throws Exception {
        String responseBody = mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:aegis:problem:malformed-payload"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(responseBody).doesNotContain("JsonParseException");
    }

    @Test
    void sanitizesUnexpectedInternalErrorsToPreventInformationLeakage() throws Exception {
        String responseBody = mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:aegis:problem:internal-error"))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(responseBody).doesNotContain("password", "aegis_user");
    }
}
