package com.example.course.security;

import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;
import com.example.course.entity.User;
import com.example.course.mapper.UserMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserMapper userMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "未登录或登录已过期");
        }
        String token = header.substring(7);
        Long userId;
        try {
            // 只验签一次，后续字段全部从同一份 Claims 中读取
            Claims claims = jwtTokenProvider.parseClaims(token);
            userId = Long.valueOf(claims.getSubject());
        } catch (Exception e) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "未登录或登录已过期");
        }

        // 每个请求核对一次账号状态：禁用账号后，已经签发的 token 必须立即失效，
        // 否则管理员禁用账号还要等 token 过期才生效。主键查询，成本可接受。
        User user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(),
                    "账号已被禁用或不存在，请重新登录");
        }
        // 角色以数据库为准：管理员调整角色后无需等 token 过期
        request.setAttribute("userId", user.getId());
        request.setAttribute("username", user.getUsername());
        request.setAttribute("role", user.getRole());
        // 审计写入点从这里取操作人，省得把 operatorId 加到每个 Service 方法签名上
        AuditContext.set(new AuditContext.Operator(
                user.getId(), user.getUsername(), user.getRole(), clientIp(request)));
        return true;
    }

    /**
     * 请求结束必须清掉 ThreadLocal：Tomcat 线程复用，残留会把上一个请求的操作人带到下一个请求。
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        AuditContext.clear();
    }

    /** 取真实客户端 IP，兼容经过 Nginx 反向代理的情况 */
    private String clientIp(HttpServletRequest request) {
        return com.example.course.support.ClientIp.resolve(request);
    }
}
