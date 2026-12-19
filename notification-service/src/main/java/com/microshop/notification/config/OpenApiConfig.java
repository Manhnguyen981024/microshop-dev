package com.microshop.notification.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger UI: http://localhost:8084/swagger-ui.html, OpenAPI JSON: /v3/api-docs.
 * User hien tai lay tu JWT (Bearer token do auth-service cap).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info().title("Notification Service API").version("1.0").description("Thong bao sinh ra tu event order-events."))
                .servers(List.of(new Server().url("/")));
    }
}
