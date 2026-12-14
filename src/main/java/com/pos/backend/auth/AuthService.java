package com.pos.backend.auth;

import com.pos.backend.auth.dto.AuthUserResponse;
import com.pos.backend.auth.dto.LoginRequest;
import com.pos.backend.common.exception.AuthenticationFailedException;
import com.pos.backend.common.exception.TooManyAttemptsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
@Profile("!nosecurity")   // needs the AuthenticationManager bean, which only exists with security on
public class AuthService {

    // One message for every failure: never reveal whether the username exists, is inactive, etc.
    private static final String GENERIC_LOGIN_ERROR = "Invalid username or password";
    private static final int MAX_PASSWORD_BYTES = 72;   // BCrypt cannot use more than 72 bytes

    private final AuthenticationManager authenticationManager;
    private final LoginAttemptService loginAttemptService;

    // Verifies the credentials and returns the authenticated user.
    // HTTP-agnostic: it knows nothing about sessions or cookies (the Controller handles those).
    public Authentication authenticate(LoginRequest request) {
        String username = request.getUsername().trim().toLowerCase(Locale.ROOT);

        if (loginAttemptService.isBlocked(username)) {
            throw new TooManyAttemptsException("Too many failed login attempts. Try again later.");
        }
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            loginAttemptService.recordFailure(username);   // BCrypt would silently cut it, so reject
            throw new AuthenticationFailedException(GENERIC_LOGIN_ERROR);
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, request.getPassword()));
        } catch (AuthenticationServiceException ex) {
            throw ex;   // infrastructure problem (e.g. database down): not a wrong password, must not count as one
        } catch (AuthenticationException ex) {
            loginAttemptService.recordFailure(username);
            log.warn("Failed login attempt for username '{}'", username);   // username matches ^[A-Za-z0-9._-]+$, safe to log
            throw new AuthenticationFailedException(GENERIC_LOGIN_ERROR);
        }

        loginAttemptService.recordSuccess(username);
        log.info("User '{}' authenticated", username);
        return authentication;
    }

    public AuthUserResponse toResponse(CustomUserDetails user) {
        return AuthUserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .role(user.getRole())
                .build();
    }
}