package com.microshop.gateway.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger UI chung tai http://localhost:8080/swagger-ui.html.
 * Dropdown liet ke tai lieu cua tung service (route /v3/api-docs/{service} trong application.yaml).
 * Moi service khai bao server "/" nen "Try it out" goi qua gateway (cung origin).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info().title("API Gateway").version("1.0")
                        .description("Cong vao duy nhat. Cac API nghiep vu: chon service o dropdown phia tren."))
                .servers(List.of(new Server().url("/").description("API Gateway (cung origin)")));
    }
}
