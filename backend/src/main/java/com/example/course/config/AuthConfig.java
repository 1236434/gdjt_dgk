package com.example.course.config;

import com.example.course.security.AuthInterceptor;
import com.example.course.security.EnrollRateLimitInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class AuthConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final EnrollRateLimitInterceptor enrollRateLimitInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                // 登录与健康检查不鉴权；/error 是容器转发，不能再要求一次 token
                // swagger 静态资源与文档 JSON 也必须放行，否则打不开文档页面
                .excludePathPatterns("/auth/login", "/auth/register", "/error", "/health",
                        "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                .order(0);

        // 限流必须排在鉴权之后：它依赖 AuthInterceptor 写入的 userId
        registry.addInterceptor(enrollRateLimitInterceptor)
                .addPathPatterns("/enrollments")
                .order(1);
    }
}
