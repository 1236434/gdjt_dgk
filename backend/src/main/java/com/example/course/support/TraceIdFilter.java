package com.example.course.support;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 给每个请求分配一个可追踪编号（traceId）。
 *
 * <p>解决的问题：线上报「刚才选课报错了」，日志里几百行同一个时间点，没法定位是哪一次请求。
 * 有了 traceId，日志每行都带同一个编号，用户把编号报过来就能把整条链路捞出来。
 *
 * <p>放在最高优先级：异常处理器、鉴权拦截器、SQL 日志都在它之后执行，才能全都带上编号。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    /** 请求头与响应头同名，前端可以把编号显示在错误提示里 */
    public static final String HEADER = "X-Request-Id";

    /** MDC 里的键，与日志 pattern 中的 %X{traceId} 对应 */
    public static final String MDC_KEY = "traceId";

    /**
     * 只接受「大写字母 / 小写字母 / 数字 / 下划线 / 中划线」且长度 1~64 的入站编号。
     *
     * <p>不直接信任请求头：换行符会被写进日志，伪造 traceId 就能往日志里插内容（日志注入），
     * 也可能撞车把别人的链路覆盖掉。不合规就重新生成一个。
     */
    private static final Pattern SAFE_TRACE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = resolve(request.getHeader(HEADER));
        MDC.put(MDC_KEY, traceId);
        // 回写到响应头：前端报错时能看到，排查时直接对上日志
        response.setHeader(HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 线程池复用线程，不清理会把当前请求的编号带到下一个请求
            MDC.remove(MDC_KEY);
        }
    }

    private String resolve(String incoming) {
        if (incoming != null) {
            String trimmed = incoming.trim();
            if (SAFE_TRACE_ID.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    /**
     * 当前请求的 traceId；不在请求线程里（启动阶段、定时任务）时返回 null。
     */
    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
