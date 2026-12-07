package com.aegis.trivia.config;

import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import java.net.URI;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.NonNull;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Centralized RFC 7807 ({@code application/problem+json}) exception handler (ADR-004).
 * Extends {@link ResponseEntityExceptionHandler} so Spring Boot's default
 * {@code ProblemDetailsExceptionHandler} backs off cleanly while preserving standard
 * RFC 7807 responses for framework-level errors (404, 405, 415) and enforcing
 * deterministic, sanitized error contracts for untrusted clients.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    static final URI TYPE_VALIDATION_FAILED = URI.create("urn:aegis:problem:validation-failed");
    static final URI TYPE_UNKNOWN_PROPERTY = URI.create("urn:aegis:problem:unknown-property");
    static final URI TYPE_MALFORMED_PAYLOAD = URI.create("urn:aegis:problem:malformed-payload");
    static final URI TYPE_INTERNAL_ERROR = URI.create("urn:aegis:problem:internal-error");

    public record FieldViolation(String field, String message) {}

    @Override
    @NonNull
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            @NonNull MethodArgumentNotValidException ex,
            @NonNull HttpHeaders headers,
            @NonNull HttpStatusCode status,
            @NonNull WebRequest request) {
        List<FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> new FieldViolation(
                        err.getField(),
                        Objects.requireNonNullElse(err.getDefaultMessage(), "invalid value")))
                .sorted(Comparator.comparing(FieldViolation::field).thenComparing(FieldViolation::message))
                .toList();

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "One or more request fields failed validation.");
        problem.setType(TYPE_VALIDATION_FAILED);
        problem.setTitle("Validation Failed");
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("violations", violations);
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).headers(headers).body(problem);
    }

    @Override
    @NonNull
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            @NonNull HttpMessageNotReadableException ex,
            @NonNull HttpHeaders headers,
            @NonNull HttpStatusCode status,
            @NonNull WebRequest request) {
        if (ex.getCause() instanceof UnrecognizedPropertyException unrecognized) {
            String propertyName = Objects.requireNonNullElse(unrecognized.getPropertyName(), "unknown");
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.BAD_REQUEST,
                    "Unexpected property '" + propertyName + "' is not allowed.");
            problem.setType(TYPE_UNKNOWN_PROPERTY);
            problem.setTitle("Unexpected JSON Property");
            problem.setProperty("timestamp", Instant.now());
            problem.setProperty("property", propertyName);
            return ResponseEntity.badRequest().headers(headers).body(problem);
        }

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Request body could not be parsed as valid JSON.");
        problem.setType(TYPE_MALFORMED_PAYLOAD);
        problem.setTitle("Malformed Request Payload");
        problem.setProperty("timestamp", Instant.now());
        return ResponseEntity.badRequest().headers(headers).body(problem);
    }

    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApiException(ApiException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                ex.getStatus(),
                Objects.requireNonNullElse(ex.getMessage(), ex.getTitle()));
        problem.setType(ex.getType());
        problem.setTitle(ex.getTitle());
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedError(Exception ex) {
        // Log full diagnostic context server-side only; never expose internals to clients
        log.error("Unhandled exception while processing HTTP request", ex);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred.");
        problem.setType(TYPE_INTERNAL_ERROR);
        problem.setTitle("Internal Server Error");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
