package com.helpdesk.ai.service;

import com.helpdesk.ai.dto.request.*;
import com.helpdesk.ai.dto.response.AuthResponse;
import com.helpdesk.ai.dto.response.CurrentUserResponse;
import com.helpdesk.ai.dto.response.ForgotPasswordResponse;

/** Authentication and password-management operations backed by PostgreSQL and JWT. */
public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    CurrentUserResponse getCurrentUser(String email);
    void changePassword(String email, ChangePasswordRequest request, String bearerHeader);
    ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request);
    void resetPassword(ResetPasswordRequest request);
    void logout(String bearerHeader);
}
