package com.aegis.trivia.config;

import java.net.URI;
import org.springframework.http.HttpStatus;

/**
 * Domain/API exception mapped directly to an RFC 7807 {@code ProblemDetail}
 * by {@link GlobalExceptionHandler}.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final URI type;
    private final String title;

    public ApiException(HttpStatus status, URI type, String title, String detail) {
        super(detail);
        this.status = status;
        this.type = type;
        this.title = title;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public URI getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public static ApiException notFound(String detail) {
        return new ApiException(
                HttpStatus.NOT_FOUND,
                URI.create("urn:aegis:problem:not-found"),
                "Resource Not Found",
                detail);
    }

    public static ApiException conflict(String detail) {
        return new ApiException(
                HttpStatus.CONFLICT,
                URI.create("urn:aegis:problem:conflict"),
                "Invalid State Transition",
                detail);
    }

    public static ApiException gone(String detail) {
        return new ApiException(
                HttpStatus.GONE,
                URI.create("urn:aegis:problem:round-expired"),
                "Round Timer Expired",
                detail);
    }

    public static ApiException badRequest(String detail) {
        return new ApiException(
                HttpStatus.BAD_REQUEST,
                URI.create("urn:aegis:problem:invalid-token"),
                "Invalid Request",
                detail);
    }
}
