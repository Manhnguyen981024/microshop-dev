package com.microshop.order.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger UI: http://localhost:8082/swagger-ui.html, OpenAPI JSON: /v3/api-docs.
 * User hien tai lay tu JWT (Bearer token do auth-service cap), khong con header X-User-Id.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Order Service API")
                        .version("1.0")
                        .description("Gio hang, dat hang, thanh toan (202 Accepted, xu ly bat dong bo qua Kafka)."))
                .servers(List.of(new Server().url("/")));
    }
}
