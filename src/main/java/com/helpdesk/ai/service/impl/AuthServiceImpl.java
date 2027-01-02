package com.helpdesk.ai.service.impl;

import com.helpdesk.ai.dto.request.*;
import com.helpdesk.ai.dto.response.AuthResponse;
import com.helpdesk.ai.dto.response.CurrentUserResponse;
import com.helpdesk.ai.dto.response.ForgotPasswordResponse;
import com.helpdesk.ai.entity.AppUser;
import com.helpdesk.ai.entity.Customer;
import com.helpdesk.ai.entity.PasswordResetToken;
import com.helpdesk.ai.entity.SupportAgent;
import com.helpdesk.ai.enums.UserRole;
import com.helpdesk.ai.exception.BadRequestException;
import com.helpdesk.ai.exception.ConflictException;
import com.helpdesk.ai.exception.ResourceNotFoundException;
import com.helpdesk.ai.repository.AppUserRepository;
import com.helpdesk.ai.repository.CustomerRepository;
import com.helpdesk.ai.repository.PasswordResetTokenRepository;
import com.helpdesk.ai.repository.SupportAgentRepository;
import com.helpdesk.ai.security.JwtService;
import com.helpdesk.ai.security.TokenBlacklistService;
import com.helpdesk.ai.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

/** Default {@link AuthService} implementation storing BCrypt passwords in PostgreSQL and issuing HS256 JWTs. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final Duration RESET_TOKEN_TTL = Duration.ofMinutes(15);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AppUserRepository appUserRepository;
    private final CustomerRepository customerRepository;
    private final SupportAgentRepository supportAgentRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        UserRole targetRole = request.role();

        if (targetRole != UserRole.CUSTOMER && targetRole != UserRole.AGENT) {
            throw new BadRequestException("Only CUSTOMER or AGENT roles can be registered through this endpoint.");
        }

        // An administrator supplies a temporary password, even for a customer account.
        boolean createdByAdmin = isCurrentUserAdmin();
        if (targetRole == UserRole.AGENT && !createdByAdmin) {
            log.warn("Unauthorized AGENT registration attempt rejected.");
            throw new AccessDeniedException("Only ADMIN can register a support agent.");
        }

        String normalizedEmail = request.email().strip().toLowerCase(Locale.ROOT);
        if (appUserRepository.existsByEmailIgnoreCase(normalizedEmail)
                || customerRepository.existsByEmailIgnoreCase(normalizedEmail)
                || supportAgentRepository.findByEmailIgnoreCase(normalizedEmail).isPresent()) {
            log.warn("User registration rejected, duplicate found. conflict_field: email");
            throw new ConflictException("An account with this email already exists.");
        }

        AppUser user = new AppUser(
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                targetRole,
                true,
                createdByAdmin
        );
        AppUser savedUser = appUserRepository.save(user);

        if (targetRole == UserRole.CUSTOMER) {
            Customer customer = new Customer(
                    request.firstName(),
                    request.lastName(),
                    normalizedEmail,
                    request.location()
            );
            customer.linkUser(savedUser);
            Customer savedCustomer = customerRepository.save(customer);
            log.info("Customer registered. user_id: {}, customer_id: {}", savedUser.getId(), savedCustomer.getId());
        } else {
            SupportAgent agent = new SupportAgent(
                    request.firstName(),
                    request.lastName(),
                    normalizedEmail,
                    request.location()
            );
            agent.linkUser(savedUser);
            SupportAgent savedAgent = supportAgentRepository.save(agent);
            log.info("Support agent registered. user_id: {}, agent_id: {}", savedUser.getId(), savedAgent.getId());
        }

        // Confirm creation without signing the administrator in as the new user.
        if (createdByAdmin) {
            return new AuthResponse(null, null, 0, savedUser.getId(), savedUser.getEmail(),
                    savedUser.getRole(), savedUser.isMustChangePassword());
        }
        return buildAuthResponse(savedUser);
    }

    private boolean isCurrentUserAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /**
     * Authenticates an enabled account by email and password and issues a JWT access token.
     * Spring Security loads the stored credentials through {@code CustomUserDetailsService}
     * and checks the submitted password against the stored BCrypt hash.
     *
     * @param request the submitted email address and password
     * @return the bearer token, its lifetime, and the authenticated user's account details
     * @throws org.springframework.security.core.AuthenticationException if authentication fails
     * @throws ResourceNotFoundException if the account cannot be reloaded after authentication
     */
    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        // Normalize the email the same way registration does.
        String normalizedEmail = request.email().strip().toLowerCase(Locale.ROOT);
        // Spring Security checks the account status and password, throwing on failure.
        //UsernamePasswordAuthenticationToken holds the submitted email and password.
        //AuthenticationManager delegates credential verification to Spring Security's DaoAuthenticationProvider.
        //If authentication fails, an exception is thrown, and the remaining login code does not execute.
        authenticationManager.authenticate(
                // Use the email as the username and pass the password exactly as submitted.
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        // Reload the AppUser for its ID and password-change flag, which the security principal lacks.
        AppUser user = appUserRepository.findByEmailIgnoreCase(normalizedEmail)
                // Stop before issuing a token if the account is no longer available.
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));

        // Record the successful login without logging credentials or the token.
        log.info("User logged in. user_id: {}, role: {}", user.getId(), user.getRole());
        // Generate the JWT and include its lifetime and account details in the response.
        return buildAuthResponse(user);
    }

    /**
     * Loads the authenticated caller's account details from the database.
     *
     * @param email the email from the request's authenticated principal
     * @return the account ID, email, role, and password-change requirement
     * @throws ResourceNotFoundException if no account matches the authenticated email
     */
    @Override
    @Transactional(readOnly = true)
    public CurrentUserResponse getCurrentUser(String email) {
        // Look up the account using the identity supplied by the controller.
        AppUser user = appUserRepository.findByEmailIgnoreCase(email)
                // The account may have been deleted since the token was issued.
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        // Return the current database values, including any role changes since login.
        return new CurrentUserResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isMustChangePassword()
        );
    }

    @Override
    @Transactional
    public void changePassword(String email, ChangePasswordRequest request, String bearerHeader) {
        AppUser user = appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            log.warn("Password change rejected: current password mismatch. user_id: {}", user.getId());
            throw new BadRequestException("Current password is incorrect.");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must be different from the current password.");
        }

        user.updatePasswordHash(passwordEncoder.encode(request.newPassword()));
        appUserRepository.save(user);
        revokeBearerToken(bearerHeader);
        log.info("Password changed. user_id: {}", user.getId());
    }

    /**
     * Creates a 15-minute password reset token for an enabled account.
     *
     * @param request the email address used to find the account
     * @return a message and, in this local demo, the raw token if one was created
     */
    @Override
    @Transactional
    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        // Remove surrounding spaces and convert the email to lowercase.
        String normalizedEmail = request.email().strip().toLowerCase(Locale.ROOT);
        // Look up the account even if the stored email uses different capitalization.
        var userOpt = appUserRepository.findByEmailIgnoreCase(normalizedEmail);

        // Skip token creation if the account is missing or disabled.
        if (userOpt.isEmpty() || !userOpt.get().isEnabled()) {
            // End the request without saving a reset record.
            return new ForgotPasswordResponse(
                    // Use the same message for missing and disabled accounts.
                    "If an active account exists for this email, a password reset token has been generated.",
                    // Leave the token field empty.
                    null
            );
        }

        // Get the enabled account confirmed by the check above.
        AppUser user = userOpt.get();
        // Generate a random secret for the user to submit with the new password.
        String rawToken = generateRawResetToken();
        // Hash the token so we can verify it later without storing the secret.
        String tokenHash = sha256Hex(rawToken);
        // Link the hash to this account and set the expiry to 15 minutes from now.
        PasswordResetToken resetToken = new PasswordResetToken(user, tokenHash, Instant.now().plus(RESET_TOKEN_TTL));
        // Save the reset request in the password_reset_tokens table.
        passwordResetTokenRepository.save(resetToken);

        // Log the account ID without exposing the secret token.
        log.info("Password reset token generated. user_id: {}", user.getId());
        // Return the reset details to the caller.
        return new ForgotPasswordResponse(
                // Tell the user how long the token is valid.
                "Password reset token generated (valid for 15 minutes).",
                // This local demo returns the token directly because email delivery is not configured.
                rawToken
        );
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = sha256Hex(request.token().strip());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token."));

        if (resetToken.isUsed() || resetToken.isExpired()) {
            throw new BadRequestException("Invalid or expired password reset token.");
        }

        AppUser user = resetToken.getUser();
        // A reset must also replace a temporary password before clearing the flag.
        if (user.isMustChangePassword() && passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must be different from the current password.");
        }
        user.updatePasswordHash(passwordEncoder.encode(request.newPassword()));
        resetToken.markUsed();
        appUserRepository.save(user);
        passwordResetTokenRepository.save(resetToken);
        log.info("Password reset completed. user_id: {}", user.getId());
    }

    @Override
    public void logout(String bearerHeader) {
        revokeBearerToken(bearerHeader);
    }

    private AuthResponse buildAuthResponse(AppUser user) {
        String token = jwtService.generateAccessToken(user);
        return new AuthResponse(
                token,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isMustChangePassword()
        );
    }

    private void revokeBearerToken(String bearerHeader) {
        if (bearerHeader == null || !bearerHeader.startsWith("Bearer ")) {
            return;
        }
        String token = bearerHeader.substring("Bearer ".length()).strip();
        jwtService.parseAndValidate(token)
                .ifPresent(claims -> tokenBlacklistService.revoke(claims.jti(), claims.expiresAt()));
    }

    /**
     * Creates a new secret token for a password reset request.
     * The user receives this token, and the service stores only its hash.
     *
     * @return a random 43-character token that can be included in a reset link
     */
    private static String generateRawResetToken() {
        // Reserve space for the 32 random bytes that will make up the token.
        byte[] bytes = new byte[32];
        // Fill the array with random values that are hard to predict.
        SECURE_RANDOM.nextBytes(bytes);
        // Convert the bytes to URL-safe Base64 text and leave off the trailing '=' padding.
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Calculates a SHA-256 hash that acts like a fingerprint for a reset token.
     * The same token always gives the same hash, so the service can find the
     * matching database record when the user submits the token.
     *
     * @param input the original reset token or the token submitted by the user
     * @return the hash as 64 lowercase hexadecimal characters (0-9 and a-f)
     * @throws IllegalStateException if the service cannot calculate the hash
     */
    private static String sha256Hex(String input) {
        // Try to calculate the hash and convert it to text.
        try {
            // Ask Java for a tool that calculates SHA-256 hashes.
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // Convert the token to UTF-8 bytes, then calculate its 32-byte hash.
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            // Write each byte as two hexadecimal characters for storage in the database.
            return HexFormat.of().formatHex(hash);
        // Handle any error that occurs while creating the hash.
        } catch (Exception ex) {
            // Stop the reset process and keep the original error as the cause.
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
