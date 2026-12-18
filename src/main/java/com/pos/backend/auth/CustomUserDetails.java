package com.pos.backend.auth;

import com.pos.backend.user.Role;
import com.pos.backend.user.User;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

// The logged-in user as Spring Security sees it (kept in the session).
// The password hash is erased right after a successful login (CredentialsContainer),
// so it never stays in the session.
public class CustomUserDetails implements UserDetails, CredentialsContainer {

    private static final long serialVersionUID = 1L;

    @Getter private final UUID id;
    private final String username;
    @Getter private final String fullName;
    @Getter private final Role role;
    private final boolean active;
    private String passwordHash;

    private CustomUserDetails(UUID id, String username, String fullName, Role role,
                              boolean active, String passwordHash) {
        this.id = id;
        this.username = username;
        this.fullName = fullName;
        this.role = role;
        this.active = active;
        this.passwordHash = passwordHash;
    }

    public static CustomUserDetails from(User user) {
        return new CustomUserDetails(user.getId(), user.getUsername(), user.getFullName(),
                user.getRole(), "ACTIVE".equals(user.getStatus()), user.getPasswordHash());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isEnabled() {
        return active;   // INACTIVE users cannot log in
    }

    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }

    // The session registry identifies "the same user" with these (by id only)
    @Override
    public boolean equals(Object o) {
        return o instanceof CustomUserDetails other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}