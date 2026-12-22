package com.microshop.gateway.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
public class GatewayController {

    /** UI goi de biet ai dang dang nhap. KHONG tra access token ra browser (BFF). */
    @GetMapping("/api/me")
    Map<String, Object> me(@AuthenticationPrincipal OidcUser user) {
        List<String> roles = user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5))
                .sorted().toList();
        log.info("action=GATEWAY_ME userId={} username={} roles={}", user.getSubject(), user.getPreferredUsername(), roles);
        return Map.of(
                "id", user.getSubject(),
                "username", user.getPreferredUsername(),
                "name", user.getFullName() != null ? user.getFullName() : user.getPreferredUsername(),
                "picture", user.getPicture() != null ? user.getPicture() : "",
                "roles", roles);
    }
}
