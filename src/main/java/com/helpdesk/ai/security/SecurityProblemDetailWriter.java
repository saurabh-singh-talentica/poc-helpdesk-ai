package com.helpdesk.ai.security;

//import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * Writes standardized RFC 7807 {@link ProblemDetail} JSON error responses for Spring Security failures.
 *
 * <p><b>Why this class is needed:</b> {@code @RestControllerAdvice} ({@code GlobalExceptionHandler})
 * only handles exceptions thrown inside Spring MVC controllers. Authentication (401 Unauthorized)
 * and authorization (403 Forbidden) failures happen earlier in the Spring Security filter chain,
 * before the request reaches any controller. This helper ensures security errors return the exact
 * same {@code application/problem+json} format as the rest of the API.
 */
// Register this helper as a Spring bean so SecurityConfig can inject it into security handlers.
@Component
// Generate a constructor for all final fields (constructor injection for ObjectMapper).
@RequiredArgsConstructor
public class SecurityProblemDetailWriter {

    // Jackson ObjectMapper used to convert the ProblemDetail object into JSON bytes.
    private final ObjectMapper objectMapper;

    /**
     * Builds a {@link ProblemDetail} and writes it directly to the HTTP response stream.
     *
     * @param request  the incoming HTTP request (used to set the error {@code instance} path)
     * @param response the HTTP response to write the status, headers, and JSON body into
     * @param status   the HTTP error status (e.g. {@code 401 UNAUTHORIZED} or {@code 403 FORBIDDEN})
     * @param detail   a human-readable explanation of why the request was rejected
     * @throws IOException if writing the JSON body to the response output stream fails
     */
    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        // Stop immediately if the response was already sent to the client (cannot write headers/body twice).
        if (response.isCommitted()) {
            // Exit without modifying the already-committed response.
            return;
        }

        // Create a standard RFC 7807 ProblemDetail object with the HTTP status code and detail message.
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        // Set "type" to "about:blank", meaning the HTTP status code itself describes the error type.
        problemDetail.setType(URI.create("about:blank"));
        // Set "title" to the standard HTTP reason phrase (e.g. "Unauthorized" or "Forbidden").
        problemDetail.setTitle(status.getReasonPhrase());
        // Set "instance" to the request path that failed (e.g. "/api/v1/tickets").
        problemDetail.setInstance(URI.create(request.getRequestURI()));

        // Set the numeric HTTP status code on the response (e.g. 401 or 403).
        response.setStatus(status.value());
        // Set Content-Type to "application/problem+json" as required by RFC 7807.
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        // Ensure the response body is encoded using UTF-8.
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        // Serialize the ProblemDetail object as JSON and write it directly to the HTTP response body.
        objectMapper.writeValue(response.getOutputStream(), problemDetail);
    }
}
