package com.helpdesk.ai.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Helps Spring Security answer "Who is making this request?" before the controller runs.
 *
 * <p>After login, the client receives an access token called a JSON Web Token (JWT).
 * The client sends this token with each protected request so the user does not
 * have to enter a password every time.
 *
 * <p>For example, when Arya calls {@code GET /api/v1/auth/me}, this filter checks
 * her token. If the checks pass, it gives Spring Security her email and role for
 * this request. The controller can then call {@code authentication.getName()}
 * to get Arya's email and look up her account.
 *
 * <p>This filter also runs on public requests. Without a valid token, a user can
 * still reach {@code POST /api/v1/auth/login}, but Spring Security rejects a request to
 * {@code /api/v1/auth/me} with HTTP 401.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    // Include the separating space so extraction starts at the first token character.
    private static final String BEARER_PREFIX = "Bearer ";

    // Validate the JWT and extract its claims.
    private final JwtService jwtService;
    // Check whether this token ID was revoked before expiration.
    private final TokenBlacklistService tokenBlacklistService;

    /**
     * Checks the access token and passes the request to the next filter.
     *
     * <p>If Spring Security already knows who is making this request, this method
     * skips the token check. Otherwise, it looks for {@code Authorization: Bearer <token>}
     * in the request headers. It validates the token and asks Redis whether the token
     * was cancelled, for example after logout.
     *
     * <p>If the token is missing or fails a check, this method passes the request
     * along without signing the user in. Spring Security then checks whether the
     * requested API requires a signed-in user.
     *
     * @param request the HTTP request sent by the client
     * @param response the HTTP response the application sends back to the client
     * @param filterChain the remaining steps that process the request
     * @throws ServletException if a later filter or servlet fails to process the request
     * @throws IOException if reading the request or writing the response fails
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        // Read the optional Authorization header, for example "Bearer <jwt>".
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        // Process only bearer credentials and preserve any existing authentication.
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX) && SecurityContextHolder.getContext().getAuthentication() == null) {

            // Remove the scheme and surrounding whitespace before validating the token.
            String token = authHeader.substring(BEARER_PREFIX.length()).strip();
            // An invalid signature, issuer, expiration, or token structure yields an empty Optional.
            jwtService.parseAndValidate(token)
                    // Discard the claims if Redis reports this specific token ID as revoked.
                    .filter(claims -> !tokenBlacklistService.isRevoked(claims.jti()))
                    // Only accepted claims can establish an authenticated caller.
                    .ifPresent(claims -> {
                        // A temporary password proves identity but grants no business role.
                        // This token stays restricted even after the user changes the password.
                        List<SimpleGrantedAuthority> authorities = claims.mustChangePassword()
                                ? List.of()
                                : List.of(new SimpleGrantedAuthority("ROLE_" + claims.role().name()));
                        // The three-argument constructor marks the caller as authenticated.
                        var authentication = new UsernamePasswordAuthenticationToken(
                                // Use the JWT subject as the principal returned by getName().
                                claims.email(),
                                // No password is needed after bearer token validation.
                                null,
                                // Supply the granted role for downstream authorization checks.
                                authorities
                        );
                        // Attach the remote address and any existing session ID as request metadata.
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        // Make this caller available to authorization rules and controllers.
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
        }

        // Continue even without authentication so public endpoints remain accessible.
        filterChain.doFilter(request, response);
    }
}
