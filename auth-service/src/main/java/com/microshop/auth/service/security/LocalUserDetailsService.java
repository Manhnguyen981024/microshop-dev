package com.microshop.auth.service.security;

import com.microshop.auth.entity.AppUser;
import com.microshop.auth.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Dang nhap bang username/password (chi ap dung cho user LOCAL - tai khoan demo). */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocalUserDetailsService implements UserDetailsService {

    private final UserService userService;

    @Override
    public UserDetails loadUserByUsername(String username) {
        log.info("action=LOCAL_LOGIN_LOAD_USER username={}", username);
        AppUser user = userService.findLocalUser(username)
                .orElseThrow(() -> {
                    log.warn("action=LOCAL_LOGIN_USER_NOT_FOUND username={}", username);
                    return new UsernameNotFoundException(username);
                });
        if (!user.isEnabled()) {
            log.warn("action=LOCAL_LOGIN_USER_DISABLED username={} userId={}", username, user.getId());
        }
        // Tra ve org.springframework.security.core.userdetails.User (kieu chuan) vi principal nay
        // duoc serialize vao bang oauth2_authorization.
        return User.withUsername(user.getUsername())
                .password(user.getPasswordHash())
                .disabled(!user.isEnabled())
                .authorities(user.getRoles().stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r.name())).toList())
                .build();
    }
}
