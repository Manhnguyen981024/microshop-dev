package com.microshop.auth.config;

import com.microshop.auth.entity.Role;
import com.microshop.auth.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Khoi tao du lieu lan dau chay (idempotent: chay lai khong tao trung):
 * <ul>
 *   <li>Dang ky 2 OAuth2 client: api-gateway va order-service.</li>
 *   <li>Tao tai khoan demo (neu microshop.auth.demo-users=true), qua UserService.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BootstrapData implements ApplicationRunner {

    private final RegisteredClientRepository clients;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties props;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        log.info("action=BOOTSTRAP_START demoUsers={}", props.demoUsers());
        registerGatewayClient();
        registerOrderServiceClient();
        if (props.demoUsers()) {
            // demo: password = username
            userService.createLocalUserIfMissing("user", "Demo User", "user", EnumSet.of(Role.USER));
            userService.createLocalUserIfMissing("admin", "Demo Admin", "admin", EnumSet.of(Role.USER, Role.ADMIN));
        }
        log.info("action=BOOTSTRAP_DONE");
    }

    /**
     * api-gateway = "Backend For Frontend". Client CONFIDENTIAL (co secret, luu o server, khong lo ra browser).
     * Authorization Code + PKCE + Refresh Token: dung luong khuyen nghi cua OAuth 2.1.
     */
    private void registerGatewayClient() {
        var cfg = props.gateway();
        if (clients.findByClientId(cfg.clientId()) != null) {
            log.info("action=OAUTH2_CLIENT_EXISTS clientId={} note=SKIP_REGISTER", cfg.clientId());
            return;
        }
        clients.save(RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId(cfg.clientId())
                .clientName("MicroShop API Gateway")
                .clientSecret(passwordEncoder.encode(cfg.clientSecret()))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUri(cfg.redirectUri())
                .postLogoutRedirectUri(cfg.postLogoutRedirectUri())
                .scope(OidcScopes.OPENID)
                .scope(OidcScopes.PROFILE)
                .scope(OidcScopes.EMAIL)
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)                 // bat buoc PKCE
                        .requireAuthorizationConsent(false)    // first-party app, khong hien man hinh consent
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(Duration.ofMinutes(5))   // ngan: lo token thi thiet hai nho
                        .refreshTokenTimeToLive(Duration.ofHours(8))
                        .reuseRefreshTokens(false)                      // refresh token rotation
                        .build())
                .build());
        log.info("action=OAUTH2_CLIENT_REGISTERED clientId={}", cfg.clientId());
    }

    /** order-service goi product-service: dung token cua CHINH order-service (khong co user). */
    private void registerOrderServiceClient() {
        var cfg = props.orderService();
        if (clients.findByClientId(cfg.clientId()) != null) {
            log.info("action=OAUTH2_CLIENT_EXISTS clientId={} note=SKIP_REGISTER", cfg.clientId());
            return;
        }
        clients.save(RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId(cfg.clientId())
                .clientName("Order Service (service-to-service)")
                .clientSecret(passwordEncoder.encode(cfg.clientSecret()))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .scope("product.read")
                .tokenSettings(TokenSettings.builder().accessTokenTimeToLive(Duration.ofMinutes(5)).build())
                .build());
        log.info("action=OAUTH2_CLIENT_REGISTERED clientId={}", cfg.clientId());
    }
}
