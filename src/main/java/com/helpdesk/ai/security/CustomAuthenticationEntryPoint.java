package com.helpdesk.ai.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Custom Spring Security {@link AuthenticationEntryPoint} that returns an RFC 7807
 * {@code application/problem+json} 401 Unauthorized response for unauthenticated requests.
 */
@Component
@RequiredArgsConstructor
public class CustomAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final SecurityProblemDetailWriter problemDetailWriter;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException authException) throws IOException {
        problemDetailWriter.write(request, response, HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }
}
