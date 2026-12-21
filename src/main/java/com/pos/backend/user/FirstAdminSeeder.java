package com.pos.backend.user;

import com.pos.backend.common.util.TextUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

// Creates the very first ADMIN on an empty system. Does nothing once an active ADMIN exists.
@Component
@RequiredArgsConstructor
@Slf4j
public class FirstAdminSeeder implements ApplicationRunner {

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,50}$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.username:}")
    private String adminUsername;

    @Value("${app.admin.password:}")
    private String adminPassword;

    @Value("${app.admin.full-name:Owner}")
    private String adminFullName;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.countByRoleAndStatus(Role.ADMIN, "ACTIVE") > 0) {
            return;   // normal case: an admin already exists
        }
        if (adminUsername.isBlank() || adminPassword.isBlank()) {
            log.warn("No active ADMIN exists and ADMIN_USERNAME / ADMIN_PASSWORD are not set. "
                    + "Nobody can log in. Set them in the .env file and restart.");
            return;
        }

        String username = adminUsername.trim().toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(username).matches()) {
            throw new IllegalStateException("ADMIN_USERNAME must be 3-50 characters: letters, digits, . _ -");
        }
        if (adminPassword.length() < 8
                || adminPassword.getBytes(StandardCharsets.UTF_8).length > 72
                || adminPassword.equalsIgnoreCase(username)) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must be at least 8 characters, at most 72 bytes, and different from the username");
        }
        if (userRepository.existsByUsername(username)) {
            throw new IllegalStateException("User '" + username + "' already exists but is not an active ADMIN. "
                    + "Choose another ADMIN_USERNAME or fix that user in the database.");
        }

        userRepository.saveAndFlush(User.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(adminPassword))
                .fullName(TextUtils.collapseSpaces(adminFullName))
                .role(Role.ADMIN)
                .status("ACTIVE")
                .build());

        // never log the password
        log.info("First ADMIN user '{}' created. Remove ADMIN_PASSWORD from the .env file now "
                + "and change this password after the first login.", username);
    }
}