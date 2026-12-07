package com.microshop.product.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger UI: http://localhost:8081/swagger-ui.html, OpenAPI JSON: /v3/api-docs.
 * Tam thoi chua co xac thuc: moi API deu "Try it out" duoc ngay.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Product Service API")
                        .version("1.0")
                        .description("CRUD san pham (chua co xac thuc)."))
                // Server tuong doi -> "Try it out" goi dung host dang mo Swagger (truc tiep hoac qua gateway)
                .servers(List.of(new Server().url("/")));
    }
}
