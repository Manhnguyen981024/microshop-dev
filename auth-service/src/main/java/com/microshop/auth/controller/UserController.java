package com.microshop.auth.controller;

import com.microshop.auth.dto.ChangeRolesRequest;
import com.microshop.auth.dto.UserResponse;
import com.microshop.auth.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Tang controller: chi nhan request, validate, goi service va tra HTTP status. Khong chua nghiep vu.
 * <pre>
 * GET /api/users/me                    200 | 404   profile cua user dang dang nhap
 * GET /api/admin/users                 200         (ADMIN) danh sach user
 * PUT /api/admin/users/{id}/roles      200 | 404   (ADMIN) phan quyen, body: {"roles":["USER","ADMIN"]}
 * </pre>
 * Quyen ADMIN duoc kiem tra o WebSecurityConfig (/api/admin/** -> hasRole("ADMIN")).
 */
@Tag(name = "Users", description = "Profile user va phan quyen")
@RestController
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "Profile cua user dang dang nhap (lay id tu claim \"sub\" cua JWT)")
    @GetMapping("/api/users/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getProfile(UUID.fromString(jwt.getSubject()));
    }

    @Operation(summary = "(ADMIN) Danh sach user")
    @GetMapping("/api/admin/users")
    public List<UserResponse> all() {
        return userService.findAll();
    }

    @Operation(summary = "(ADMIN) Phan quyen user")
    @PutMapping("/api/admin/users/{id}/roles")
    public UserResponse changeRoles(@PathVariable UUID id, @RequestBody @Valid ChangeRolesRequest request) {
        return userService.changeRoles(id, request.getRoles());
    }
}
