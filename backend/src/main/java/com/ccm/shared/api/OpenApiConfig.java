package com.ccm.shared.api;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI documentation (Swagger UI at /swagger-ui.html). */
@Configuration
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Paste the access token returned by POST /api/v1/auth/login"
)
public class OpenApiConfig {

    @Bean
    public OpenAPI ccmOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Construction Contract Management API")
                .description("Modular monolith backend for construction contract lifecycle management.")
                .version("v1"));
    }
}
