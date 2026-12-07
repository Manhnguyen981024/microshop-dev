package com.microshop.order.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger UI: http://localhost:8082/swagger-ui.html, OpenAPI JSON: /v3/api-docs.
 * Tam thoi chua co xac thuc: user hien tai lay tu header X-User-Id (nhap tren Swagger).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Order Service API")
                        .version("1.0")
                        .description("Gio hang va don hang. Chua co xac thuc: truyen user qua header X-User-Id."))
                .servers(List.of(new Server().url("/")));
    }
}
