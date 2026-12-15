package com.microshop.auth.config;

import com.microshop.auth.service.SigningKeyService;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

/**
 * Phan "Authorization Server" (OAuth 2.1 + OpenID Connect 1.0).
 * <p>
 * Endpoint chinh (xem http://localhost:9000/.well-known/openid-configuration):
 * <pre>
 * /oauth2/authorize   - browser duoc redirect toi day de dang nhap
 * /oauth2/token       - doi code lay token, refresh token, client_credentials
 * /oauth2/jwks        - public key de cac service tu verify chu ky JWT (khong can goi lai auth-service)
 * /userinfo           - thong tin user (OIDC)
 * /connect/logout     - OIDC RP-initiated logout
 * </pre>
 * Noi dung token (claim roles, preferred_username...) duoc them o service/security/JwtTokenCustomizer.
 */
@Configuration
public class AuthorizationServerConfig {

    @Bean
    @Order(1)
    SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .oauth2AuthorizationServer(as -> {
                    // Chain nay CHI ap dung cho cac endpoint cua Authorization Server
                    http.securityMatcher(as.getEndpointsMatcher());
                    as.oidc(Customizer.withDefaults());
                })
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                // Chua dang nhap ma vao /oauth2/authorize tu browser -> chuyen sang trang /login
                .exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint("/login"),
                        new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
                // /userinfo nhan Bearer access token
                .oauth2ResourceServer(rs -> rs.jwt(Customizer.withDefaults()));
        return http.build();
    }

    // ------------------------------------------------------------------ luu tru (PostgreSQL)

    /** Client (gateway, order-service) luu trong bang oauth2_registered_client, xem BootstrapData. */
    @Bean
    RegisteredClientRepository registeredClientRepository(JdbcOperations jdbc) {
        return new JdbcRegisteredClientRepository(jdbc);
    }

    /** Code / access token / refresh token da cap: restart auth-service van khong mat phien. */
    @Bean
    OAuth2AuthorizationService authorizationService(JdbcOperations jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationService(jdbc, clients);
    }

    @Bean
    OAuth2AuthorizationConsentService authorizationConsentService(JdbcOperations jdbc, RegisteredClientRepository clients) {
        return new JdbcOAuth2AuthorizationConsentService(jdbc, clients);
    }

    // ------------------------------------------------------------------ ky / verify JWT

    @Bean
    JWKSource<SecurityContext> jwkSource(SigningKeyService signingKeyService) {
        JWKSet jwkSet = new JWKSet(signingKeyService.getOrCreateSigningKey());
        return (selector, context) -> selector.select(jwkSet);
    }

    @Bean
    JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
    }

    @Bean
    AuthorizationServerSettings authorizationServerSettings(AuthProperties props) {
        // Co dinh issuer: token cap cho browser (localhost:9000) va cho container (auth-service:9000)
        // deu co cung "iss" -> resource server validate on dinh.
        return AuthorizationServerSettings.builder().issuer(props.issuer()).build();
    }
}
