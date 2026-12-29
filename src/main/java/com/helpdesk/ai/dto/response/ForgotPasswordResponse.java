package com.helpdesk.ai.dto.response;

/**
 * Response returned by forgot-password.
 * In this local POC, {@code resetToken} is returned directly because no SMTP server is configured;
 * in production, deliver the token only via email and omit it from the HTTP response.
 */
public record ForgotPasswordResponse(
        String message,
        String resetToken
) {}
