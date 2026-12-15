package com.microshop.auth.dto;

import com.microshop.auth.entity.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** DTO tra ve cho client: tach khoi entity (khong lo password_hash, provider_user_id). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

    private UUID id;
    private String username;
    private String displayName;
    private String email;
    private String avatarUrl;
    private String provider;
    private Set<Role> roles;
    private Instant createdAt;
    private Instant lastLoginAt;
}
