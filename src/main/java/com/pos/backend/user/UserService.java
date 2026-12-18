package com.pos.backend.user;

import com.pos.backend.auth.UserSessionService;
import com.pos.backend.common.exception.BusinessRuleException;
import com.pos.backend.common.exception.DuplicateResourceException;
import com.pos.backend.common.exception.ResourceNotFoundException;
import com.pos.backend.common.util.TextUtils;
import com.pos.backend.user.dto.ChangePasswordRequest;
import com.pos.backend.user.dto.ResetPasswordRequest;
import com.pos.backend.user.dto.UserCreateRequest;
import com.pos.backend.user.dto.UserResponse;
import com.pos.backend.user.dto.UserUpdateRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class UserService {

    private static final String ACTIVE = "ACTIVE";
    private static final String INACTIVE = "INACTIVE";
    private static final int MAX_PASSWORD_BYTES = 72;   // Maximum length for BCrypt (longer passwords are silently truncated, so we reject them)

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserSessionService userSessionService;

    // ---------------- CREATE ----------------

    @Transactional
    public UserResponse createUser(UserCreateRequest request) {
        String username = normalizeUsername(request.getUsername());
        requireAcceptablePassword(request.getPassword(), username);

        if (userRepository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username already exists: " + username);
        }

        User user = User.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(TextUtils.collapseSpaces(request.getFullName()))
                .role(request.getRole())
                .status(ACTIVE)
                .build();

        log.info("Creating user — username: {}, role: {}", username, request.getRole());   // never log passwords
        return toResponse(userRepository.saveAndFlush(user));
    }

    // ---------------- READ ----------------

    public UserResponse getUser(UUID id) {
        return toResponse(findUserOrThrow(id));
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAllByOrderByFullNameAsc().stream().map(this::toResponse).toList();
    }

    // ---------------- UPDATE ----------------

    @Transactional
    public UserResponse updateUser(UUID id, UserUpdateRequest request) {
        User user = findUserOrThrow(id);

        if (user.getRole() == Role.ADMIN && request.getRole() != Role.ADMIN) {
            ensureNotLastActiveAdmin(user);
        }

        user.setFullName(TextUtils.collapseSpaces(request.getFullName()));
        user.setRole(request.getRole());

        log.info("Updated user {}", id);
        return toResponse(userRepository.saveAndFlush(user));
    }

    // ---------------- STATUS ----------------

    // actingUserId = the logged-in user making this request (the Controller supplies it once auth exists)
    @Transactional
    public void deactivateUser(UUID id, UUID actingUserId) {
        if (id.equals(actingUserId)) {
            throw new BusinessRuleException("You cannot deactivate your own account");
        }
        User user = findUserOrThrow(id);
        ensureNotLastActiveAdmin(user);

        user.setStatus(INACTIVE);
        log.info("Deactivated user {}", id);
        userSessionService.expireAllSessions(id);
    }

    @Transactional
    public void reactivateUser(UUID id) {
        findUserOrThrow(id).setStatus(ACTIVE);
        log.info("Reactivated user {}", id);
    }

    // ---------------- PASSWORDS ----------------

    // A user changes their own password (must prove they know the current one)
    @Transactional
    public void changeOwnPassword(UUID userId, ChangePasswordRequest request) {
        User user = findUserOrThrow(userId);

        String current = request.getCurrentPassword();
        if (exceedsBcryptLimit(current) || !passwordEncoder.matches(current, user.getPasswordHash())) {
            throw new BusinessRuleException("Current password is incorrect");
        }
        if (request.getNewPassword().equals(current)) {
            throw new BusinessRuleException("New password must be different from the current password");
        }
        requireAcceptablePassword(request.getNewPassword(), user.getUsername());

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        log.info("User {} changed their own password", userId);
    }

    // An ADMIN sets a new password for another user
    @Transactional
    public void resetPassword(UUID id, ResetPasswordRequest request) {
        User user = findUserOrThrow(id);
        requireAcceptablePassword(request.getNewPassword(), user.getUsername());

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        log.info("Password reset for user {}", id);
        userSessionService.expireAllSessions(id);
    }

    // ---------------- helpers ----------------

    // The system must never be left without an active ADMIN
    private void ensureNotLastActiveAdmin(User user) {
        boolean isActiveAdmin = user.getRole() == Role.ADMIN && ACTIVE.equals(user.getStatus());
        if (isActiveAdmin && userRepository.countByRoleAndStatus(Role.ADMIN, ACTIVE) <= 1) {
            throw new BusinessRuleException("Cannot remove the last active ADMIN");
        }
    }

    private void requireAcceptablePassword(String password, String username) {
        if (exceedsBcryptLimit(password)) {
            throw new BusinessRuleException("Password is too long (maximum 72 bytes)");
        }
        if (password.equalsIgnoreCase(username)) {
            throw new BusinessRuleException("Password must not be the same as the username");
        }
    }

    // Length in bytes (not characters): non-English characters use several bytes each
    private boolean exceedsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    // Usernames are stored lowercase so "Admin" and "admin" can never both exist
    private String normalizeUsername(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    private User findUserOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    private UserResponse toResponse(User u) {
        return UserResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .fullName(u.getFullName())
                .role(u.getRole())
                .status(u.getStatus())
                .createdAt(u.getCreatedAt())
                .updatedAt(u.getUpdatedAt())
                .build();
    }
}