package com.pos.backend.user;

import com.pos.backend.auth.CustomUserDetails;
import com.pos.backend.user.dto.ChangePasswordRequest;
import com.pos.backend.user.dto.ResetPasswordRequest;
import com.pos.backend.user.dto.UserCreateRequest;
import com.pos.backend.user.dto.UserResponse;
import com.pos.backend.user.dto.UserUpdateRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
//@PreAuthorize("hasRole('ADMIN')")   // every endpoint here is ADMIN-only, unless a method overrides it
public class UserController {

    private final UserService userService;

    // create a cashier (or another admin)
    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        UserResponse created = userService.createUser(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> getAll() {
        return ResponseEntity.ok(userService.getAllUsers());
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(userService.getUser(id));
    }

    // change full name / role (username, password and status have their own rules)
    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> update(@PathVariable UUID id,
                                               @Valid @RequestBody UserUpdateRequest request) {
        return ResponseEntity.ok(userService.updateUser(id, request));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<Void> deactivate(@PathVariable UUID id,
                                           @AuthenticationPrincipal CustomUserDetails currentUser) {
        userService.deactivateUser(id, currentUser.getId());   // blocks self-deactivation
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/reactivate")
    public ResponseEntity<Void> reactivate(@PathVariable UUID id) {
        userService.reactivateUser(id);
        return ResponseEntity.noContent().build();
    }

    // admin sets a new password for someone else (e.g. a cashier forgot theirs)
    @PatchMapping("/{id}/reset-password")
    public ResponseEntity<Void> resetPassword(@PathVariable UUID id,
                                              @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request);
        return ResponseEntity.noContent().build();
    }

    // ANY logged-in user (cashier too) changes their own password; overrides the class-level ADMIN rule
    @PatchMapping("/me/password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> changeOwnPassword(@AuthenticationPrincipal CustomUserDetails currentUser,
                                                  @Valid @RequestBody ChangePasswordRequest request) {
        userService.changeOwnPassword(currentUser.getId(), request);
        return ResponseEntity.noContent().build();
    }
}