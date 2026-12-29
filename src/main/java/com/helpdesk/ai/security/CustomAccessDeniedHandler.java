package com.helpdesk.ai.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Custom Spring Security {@link AccessDeniedHandler} that returns an RFC 7807
 * {@code application/problem+json} 403 Forbidden response when an authenticated user lacks permission.
 */
@Component
@RequiredArgsConstructor
public class CustomAccessDeniedHandler implements AccessDeniedHandler {

    private final SecurityProblemDetailWriter problemDetailWriter;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException) throws IOException {
        problemDetailWriter.write(request, response, HttpStatus.FORBIDDEN, "You do not have permission to perform this action.");
    }
}
