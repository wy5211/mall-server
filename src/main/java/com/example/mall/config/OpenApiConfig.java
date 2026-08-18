package com.example.mall.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ≈ NestJS main.ts 里的 SwaggerModule.setup('docs', app, document)
 * 加了 Bearer 认证：Swagger 页面右上角 Authorize 填 token，
 * 之后所有请求自动带 Authorization 头 —— ≈ @ApiBearerAuth() 的全局版
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI imOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Mall Server API")
                        .description("电商学习项目：并发一致性 + 状态机（NestJS 开发者对照版）")
                        .version("v0.0.1"))
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME_NAME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
