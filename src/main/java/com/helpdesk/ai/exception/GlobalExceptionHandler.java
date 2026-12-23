package com.helpdesk.ai.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/** Converts exceptions into RFC 7807 {@link ProblemDetail} error responses. */
//@Order(Ordered.HIGHEST_PRECEDENCE) -->Not able to undetstand
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Maps {@link ResourceNotFoundException} to HTTP 404. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFoundException(ResourceNotFoundException exception){
        log.warn("Resource not found. message: {}", exception.getMessage());
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.NOT_FOUND,
                exception.getMessage());
        return problemDetail;
    }

    @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handleBadRequestException(BadRequestException exception){
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,exception.getMessage()
        );
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflictException(ConflictException exception){
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,exception.getMessage());
    }

    /** Maps request validation failures to HTTP 400 with per-field errors. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationException(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error -> errors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage()
                ));

        log.warn("Request validation failed. error_fields: {}", errors.keySet());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                        HttpStatus.BAD_REQUEST,
                        "Request validation failed"
                );

        problem.setTitle("Validation error");
        problem.setProperty("errors", errors);
        return problem;
    }
}
