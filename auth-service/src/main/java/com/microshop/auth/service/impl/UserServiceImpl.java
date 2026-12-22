package com.microshop.auth.service.impl;

import com.microshop.auth.config.AuthProperties;
import com.microshop.auth.dto.UserResponse;
import com.microshop.auth.entity.AppUser;
import com.microshop.auth.entity.AuthProvider;
import com.microshop.auth.entity.Role;
import com.microshop.auth.exception.UserNotFoundException;
import com.microshop.auth.repository.AppUserRepository;
import com.microshop.auth.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor                 // Lombok sinh constructor cho field final -> constructor injection
@Transactional(readOnly = true)          // mac dinh chi doc; method ghi tu dat @Transactional rieng
public class UserServiceImpl implements UserService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties props;

    @Override
    public UserResponse getProfile(UUID id) {
        AppUser user = getUser(id);
        log.info("action=USER_GET_PROFILE userId={} username={}", id, user.getUsername());
        return toResponse(user);
    }

    @Override
    public List<UserResponse> findAll() {
        List<UserResponse> users = userRepository.findAll().stream().map(this::toResponse).toList();
        log.info("action=ADMIN_USER_LIST resultCount={}", users.size());
        return users;
    }

    @Override
    @Transactional
    public UserResponse changeRoles(UUID id, Set<Role> roles) {
        log.info("action=USER_CHANGE_ROLES_START userId={} newRoles={}", id, roles);
        AppUser user = getUser(id);
        Set<Role> oldRoles = Set.copyOf(user.getRoles());
        user.changeRoles(roles);     // dirty checking: UPDATE app_user_role khi commit
        log.info("action=USER_CHANGE_ROLES_SUCCESS userId={} username={} oldRoles={} newRoles={}",
                id, user.getUsername(), oldRoles, roles);
        return toResponse(user);
    }

    @Override
    public Optional<AppUser> findById(UUID id) {
        log.debug("action=USER_FIND_BY_ID userId={}", id);
        return userRepository.findById(id);
    }

    @Override
    public Optional<AppUser> findByUsername(String username) {
        log.debug("action=USER_FIND_BY_USERNAME username={}", username);
        return userRepository.findByUsername(username);
    }

    @Override
    public Optional<AppUser> findLocalUser(String username) {
        log.debug("action=USER_FIND_LOCAL username={}", username);
        return userRepository.findByUsername(username).filter(u -> u.getProvider() == AuthProvider.LOCAL);
    }

    @Override
    @Transactional
    public AppUser loginWithGithub(String githubId, String login, String name, String email, String avatarUrl) {
        log.info("action=GITHUB_LOGIN_START githubId={} githubLogin={}", githubId, login);
        AppUser user = userRepository.findByProviderAndProviderUserId(AuthProvider.GITHUB, githubId)
                .orElseGet(() -> {
                    Set<Role> roles = isAdminGithubLogin(login) ? EnumSet.of(Role.USER, Role.ADMIN) : EnumSet.of(Role.USER);
                    log.info("action=GITHUB_USER_CREATED githubId={} githubLogin={} roles={}", githubId, login, roles);
                    return userRepository.save(AppUser.github(uniqueUsername(login), githubId, roles));
                });
        user.updateProfile(name != null ? name : login, email, avatarUrl);
        user.markLogin();
        log.info("action=GITHUB_LOGIN_SUCCESS userId={} username={} githubId={} roles={}",
                user.getId(), user.getUsername(), githubId, user.getRoles());
        return user;
    }

    @Override
    @Transactional
    public void createLocalUserIfMissing(String username, String displayName, String rawPassword, Set<Role> roles) {
        if (userRepository.existsByUsername(username)) {
            log.debug("action=LOCAL_USER_EXISTS username={} note=SKIP_CREATE", username);
            return;
        }
        userRepository.save(AppUser.local(username, displayName, passwordEncoder.encode(rawPassword), roles));
        log.info("action=LOCAL_USER_CREATED username={} roles={}", username, roles);
    }

    // ------------------------------------------------------------------ helper

    private AppUser getUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> {
            log.warn("action=USER_NOT_FOUND userId={}", id);
            return new UserNotFoundException(id);
        });
    }

    /** GitHub username nam trong ADMIN_GITHUB_LOGINS -> cap ADMIN o lan dang nhap dau tien. */
    private boolean isAdminGithubLogin(String login) {
        List<String> admins = props.adminGithubLogins() == null ? List.of() : props.adminGithubLogins();
        return admins.stream().anyMatch(admin -> admin.equalsIgnoreCase(login));
    }

    /** Tranh trung voi tai khoan LOCAL cung ten (vd: GitHub user ten "admin"). */
    private String uniqueUsername(String login) {
        return userRepository.existsByUsername(login) ? login + "-github" : login;
    }

    private UserResponse toResponse(AppUser u) {
        return UserResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .displayName(u.getDisplayName())
                .email(u.getEmail())
                .avatarUrl(u.getAvatarUrl())
                .provider(u.getProvider().name())
                .roles(u.getRoles())
                .createdAt(u.getCreatedAt())
                .lastLoginAt(u.getLastLoginAt())
                .build();
    }
}
