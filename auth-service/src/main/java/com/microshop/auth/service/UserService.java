package com.microshop.auth.service;

import com.microshop.auth.dto.UserResponse;
import com.microshop.auth.entity.AppUser;
import com.microshop.auth.entity.Role;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Tang nghiep vu cua user. Controller va cac lop security (dang nhap, cap token) chi phu thuoc vao interface nay.
 */
public interface UserService {

    // ------------------------------------------------------------------ dung cho REST API

    /** @throws com.microshop.auth.exception.UserNotFoundException khong tim thay */
    UserResponse getProfile(UUID id);

    List<UserResponse> findAll();

    /**
     * Phan quyen. Token hien tai cua user van giu role cu toi khi het han (5 phut): trade-off cua JWT stateless.
     * @throws com.microshop.auth.exception.UserNotFoundException khong tim thay
     */
    UserResponse changeRoles(UUID id, Set<Role> roles);

    // ------------------------------------------------------------------ dung cho dang nhap / cap token

    Optional<AppUser> findById(UUID id);

    Optional<AppUser> findByUsername(String username);

    /** Chi user LOCAL moi dang nhap bang username/password duoc. */
    Optional<AppUser> findLocalUser(String username);

    /**
     * Dang nhap GitHub: lan dau thi tao user (gan role theo danh sach admin), cac lan sau cap nhat profile.
     * Luon cap nhat last_login_at.
     */
    AppUser loginWithGithub(String githubId, String login, String name, String email, String avatarUrl);

    /** Tao tai khoan LOCAL neu chua co (dung cho tai khoan demo luc khoi dong). */
    void createLocalUserIfMissing(String username, String displayName, String rawPassword, Set<Role> roles);
}
