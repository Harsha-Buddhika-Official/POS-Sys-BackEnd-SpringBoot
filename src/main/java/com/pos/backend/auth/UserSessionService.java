package com.pos.backend.auth;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserSessionService {

    private final SessionRegistry sessionRegistry;

    // Marks all of a user's sessions as expired: their next request gets 401.
    public void expireAllSessions(UUID userId) {
        int count = 0;
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (principal instanceof CustomUserDetails details && details.getId().equals(userId)) {
                for (SessionInformation session : sessionRegistry.getAllSessions(principal, false)) {
                    session.expireNow();
                    count++;
                }
            }
        }
        log.info("Expired {} session(s) of user {}", count, userId);
    }
}