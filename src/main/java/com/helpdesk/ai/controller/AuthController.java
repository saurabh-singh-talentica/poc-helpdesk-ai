package com.helpdesk.ai.controller;

import com.helpdesk.ai.dto.request.*;
import com.helpdesk.ai.dto.response.AuthResponse;
import com.helpdesk.ai.dto.response.CurrentUserResponse;
import com.helpdesk.ai.dto.response.ForgotPasswordResponse;
import com.helpdesk.ai.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** REST endpoints for registration, login, password management, and logout using DB-backed JWT auth. */
@Tag(name = "Authentication", description = "Register customers, log in for JWT access tokens, manage passwords, and log out")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(
            summary = "Register a customer or support agent",
            description = "Role is required. CUSTOMER registration is public. "
                    + "Only an ADMIN can register an AGENT. Accounts created by an ADMIN receive a temporary "
                    + "password and must change it on first login. No access token is issued to the ADMIN."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User registered"),
            @ApiResponse(responseCode = "400", description = "Validation error or unsupported role"),
            @ApiResponse(responseCode = "403", description = "ADMIN role required to register a support agent"),
            @ApiResponse(responseCode = "409", description = "Email already registered")
    })
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @Operation(summary = "Login", description = "Returns a signed JWT. When mustChangePassword is true, "
            + "the token only grants access to /me, /change-password and /logout under /api/v1/auth. "
            + "Sign in again after changing the password.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authenticated"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Invalid email/password or disabled account")
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Returns the account associated with the bearer token on this request.
     * Spring MVC supplies the authentication established by the JWT filter.
     *
     * @param authentication the authenticated caller, whose principal is the token's email subject
     * @return HTTP 200 with the caller's current account details
     */
    @Operation(summary = "Get current authenticated user", description = "Returns the authenticated user's id, email, role, and password-change flag.")
    @GetMapping("/me")
    public ResponseEntity<CurrentUserResponse> me(Authentication authentication) {
        // getName() returns the email that JwtAuthenticationFilter set as the principal.
        return ResponseEntity.ok(authService.getCurrentUser(authentication.getName()));
    }

    @Operation(summary = "Change password", description = "Verifies the current password, updates the BCrypt hash in the database, and revokes the current JWT.")
    @PostMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(authentication.getName(), request, authHeader);
        return ResponseEntity.ok(Map.of("message", "Password changed successfully. Please sign in again."));
    }

    @Operation(summary = "Forgot password", description = "Generates a one-time password reset token valid for 15 minutes.")
    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(authService.forgotPassword(request));
    }

    @Operation(summary = "Reset password", description = "Resets the user's password using a valid one-time reset token.")
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You can now log in."));
    }

    @Operation(summary = "Logout", description = "Revokes the current JWT access token in Redis until its expiration.")
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader) {
        authService.logout(authHeader);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully."));
    }
}
