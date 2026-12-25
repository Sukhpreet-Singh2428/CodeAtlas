package com.codeatlas.api.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI codeAtlasOpenApi() {
        return new OpenAPI().info(new Info()
                .title("CodeAtlas API")
                .version("1.0.0")
                .description("Codebase Intelligence & Dependency Impact Analyzer REST API powered by a custom Java 21 graph engine."));
    }
}
