package com.microshop.auth.service.security;

import com.microshop.auth.entity.AppUser;
import com.microshop.auth.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * FEDERATED LOGIN: GitHub chi dung de XAC THUC danh tinh.
 * Lop nay chi "dich" profile GitHub sang tham so cua UserService (nghiep vu tao/cap nhat user nam o do),
 * roi tra ve principal cho Spring Security. Cac service phia sau KHONG bao gio thay token cua GitHub.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GithubOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    public static final String USER_ID_ATTRIBUTE = "microshop_user_id";

    private final OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate = new DefaultOAuth2UserService();
    private final UserService userService;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        log.info("action=OAUTH2_LOAD_USER_START provider={}", request.getClientRegistration().getRegistrationId());
        log.info("action=OAUTH2_LOAD_USER_START access_token={}", request.getAccessToken().getTokenValue());
        OAuth2User github = delegate.loadUser(request);   // goi https://api.github.com/user
        Map<String, Object> attrs = github.getAttributes();
        String login = (String) attrs.get("login");

        AppUser user = userService.loginWithGithub(
                String.valueOf(attrs.get("id")),
                login,
                (String) attrs.get("name"),
                (String) attrs.get("email"),
                (String) attrs.get("avatar_url"));

        // Principal name = id noi bo cua user (xem JwtTokenCustomizer).
        // Chi giu vai thuoc tinh, dung DefaultOAuth2User (kieu chuan) de serialize duoc vao oauth2_authorization.
        log.info("action=OAUTH2_LOAD_USER_SUCCESS provider=github githubLogin={} userId={} roles={}",
                login, user.getId(), user.getRoles());
        Map<String, Object> attributes = new HashMap<>();
        attributes.put(USER_ID_ATTRIBUTE, user.getId().toString());
        attributes.put("login", login);
        return new DefaultOAuth2User(
                user.getRoles().stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r.name())).toList(),
                attributes,
                USER_ID_ATTRIBUTE);
    }
}
