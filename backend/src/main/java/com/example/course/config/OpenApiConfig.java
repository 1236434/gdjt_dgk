package com.example.course.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置。
 *
 * <p>访问 {@code /api/swagger-ui.html}（会自动跳到 {@code /api/swagger-ui/index.html}），
 * 原始 OpenAPI JSON 在 {@code /api/v3/api-docs}。
 *
 * <p>除登录与健康检查外所有接口都要 Bearer token，这里注册一个全局的
 * {@code bearerAuth} 方案，页面上点「Authorize」填入 token 后即可直接调。
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI courseSystemOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("线上选课系统 API")
                        .version("v1")
                        .description("""
                                学生选课 / 教师录成绩 / 管理员教务管理的后端接口。

                                统一响应体为 `{ code, message, data }`，`code` 与 HTTP 状态码一致。

                                **鉴权方式**：先调 `POST /auth/login` 拿到 token，点右上角 Authorize 填入即可，\
                                不需要自己加 `Bearer ` 前缀。
                                """))
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME_NAME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("登录接口返回的 JWT")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
