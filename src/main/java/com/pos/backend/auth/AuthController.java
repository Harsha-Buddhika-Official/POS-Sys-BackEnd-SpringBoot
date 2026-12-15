package com.pos.backend.auth;

import com.pos.backend.auth.dto.AuthUserResponse;
import com.pos.backend.auth.dto.LoginRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.web.csrf.CsrfTokenRepository;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
//@Profile("!nosecurity") //to bypass the security config for testing purposes
public class AuthController {

    private final AuthService authService;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final CsrfTokenRepository csrfTokenRepository;

    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();
    private final SecurityContextHolderStrategy securityContextHolderStrategy =
            SecurityContextHolder.getContextHolderStrategy();

    // Call once before login: makes the server set the XSRF-TOKEN cookie (nothing is returned in the body)
    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken csrfToken) {
        csrfToken.getToken();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public ResponseEntity<AuthUserResponse> login(@Valid @RequestBody LoginRequest body,
                                                  HttpServletRequest request,
                                                  HttpServletResponse response) {
        Authentication authentication = authService.authenticate(body);   // business rules: in the Service

        // HTTP/session part: needs request/response, so it stays here.
        // Manual login: we must run the session strategy and save the context ourselves.
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response);

        // Save the SecurityContext in the SecurityContextHolder and in the session (via SecurityContextRepository)
        SecurityContext context = securityContextHolderStrategy.createEmptyContext();
        context.setAuthentication(authentication);
        securityContextHolderStrategy.setContext(context);

        // Save the SecurityContext in the session (via SecurityContextRepository)
        securityContextRepository.saveContext(context, request, response);

        // Rotate the CSRF token: write a fresh XSRF-TOKEN cookie so the client can keep sending X-XSRF-TOKEN
        csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(request), request, response);

        return ResponseEntity.ok(authService.toResponse((CustomUserDetails) authentication.getPrincipal()));
    }

    // Who am I? (the React app calls this on startup to know if a session is still valid)
    @GetMapping("/me")
    public ResponseEntity<AuthUserResponse> me(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(authService.toResponse(principal));
    }
}