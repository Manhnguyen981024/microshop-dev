package com.microshop.auth.service.security;

import com.microshop.auth.entity.AppUser;
import com.microshop.auth.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Them claim vao access token va ID token truoc khi ky (Spring Authorization Server tu tim bean nay):
 * <pre>
 * {
 *   "sub": "8b1c...-uuid",            // id noi bo cua user (khong phai GitHub id)
 *   "preferred_username": "octocat",
 *   "name": "The Octocat",
 *   "picture": "https://avatars.githubusercontent.com/...",
 *   "roles": ["USER", "ADMIN"]       // cac service doc claim nay de phan quyen
 * }
 * </pre>
 * Role duoc doc lai tu DB moi lan cap token -> admin doi role, user nhan quyen moi o lan refresh token ke tiep.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext> {

    private final UserService userService;

    @Override
    public void customize(JwtEncodingContext context) {
        boolean accessToken = OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType());
        boolean idToken = OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue());
        if (!accessToken && !idToken) {
            return;
        }

        // Service goi service (client_credentials): khong co user, chi co role SERVICE
        if (AuthorizationGrantType.CLIENT_CREDENTIALS.equals(context.getAuthorizationGrantType())) {
            context.getClaims().claim("roles", new ArrayList<>(List.of("SERVICE")));
            log.info("action=TOKEN_ISSUED grantType=client_credentials tokenType={} clientId={} roles=[SERVICE]",
                    context.getTokenType().getValue(), context.getRegisteredClient().getClientId());
            return;
        }

        String grantType = context.getAuthorizationGrantType().getValue();
        String clientId = context.getRegisteredClient().getClientId();
        resolveUser(context.getPrincipal()).ifPresentOrElse(user -> context.getClaims().claims(claims -> {
            claims.put("sub", user.getId().toString());
            claims.put("preferred_username", user.getUsername());
            // ArrayList (khong dung List.of / toList): claim duoc luu vao bang oauth2_authorization bang Jackson,
            // ma Jackson chi cho phep deserialize cac kieu collection "quen thuoc" (allowlist bao mat).
            claims.put("roles", user.getRoles().stream().map(Enum::name).sorted()
                    .collect(Collectors.toCollection(ArrayList::new)));
            putIfNotNull(claims, "name", user.getDisplayName());
            putIfNotNull(claims, "email", user.getEmail());
            putIfNotNull(claims, "picture", user.getAvatarUrl());
            log.info("action=TOKEN_ISSUED grantType={} tokenType={} clientId={} userId={} username={} roles={}",
                    grantType, context.getTokenType().getValue(), clientId, user.getId(), user.getUsername(), user.getRoles());
        }), () -> log.warn("action=TOKEN_CUSTOMIZE_USER_NOT_FOUND grantType={} clientId={} principal={}",
                grantType, clientId, context.getPrincipal().getName()));
    }

    /** GitHub login: principal name = user id (xem GithubOAuth2UserService). Form login: principal name = username. */
    private Optional<AppUser> resolveUser(Authentication principal) {
        if (principal.getPrincipal() instanceof OAuth2User) {
            return userService.findById(UUID.fromString(principal.getName()));
        }
        return userService.findByUsername(principal.getName());
    }

    private static void putIfNotNull(Map<String, Object> claims, String key, Object value) {
        if (value != null) {
            claims.put(key, value);
        }
    }
}
