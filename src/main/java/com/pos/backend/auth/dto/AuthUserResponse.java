package com.pos.backend.auth.dto;

import com.pos.backend.user.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthUserResponse {
    private UUID id;
    private String username;
    private String fullName;
    private Role role;
}