package com.example.course.support;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 取真实客户端 IP，兼容经过 Nginx 反向代理的情况。
 *
 * <p>拦截器（审计与限流上下文）和注册接口都要用，抽成工具类避免两处实现慢慢走偏。
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String resolve(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            // 可能有多级代理，第一个才是客户端
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "" : remote;
    }
}
