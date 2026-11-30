package com.example.course.security;

import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;
import com.example.course.config.CourseSelectionProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 选课接口限流：按学生维度做令牌桶。
 *
 * <p>抢课瞬间同一学生被前端或脚本连点，请求会直接压到数据库；
 * 这一层在进事务之前就把超出的请求挡掉，避免把连接池和行锁一起拖垮。
 *
 * <p>内存实现，适合单实例部署。多实例时需要换成 Redis 令牌桶，
 * 否则实际放行速率会变成「实例数 × capacity」。
 */
@Component
@RequiredArgsConstructor
public class EnrollRateLimitInterceptor implements HandlerInterceptor {

    /** 桶数量超过该值后触发一次过期清理，避免长期运行累积无用的学生条目 */
    private static final int CLEANUP_THRESHOLD = 10_000;

    /** 超过该时长未访问的桶视为可回收 */
    private static final long IDLE_NANOS = 10 * 60 * 1_000_000_000L;

    private final CourseSelectionProperties properties;

    private final Map<Long, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        CourseSelectionProperties.RateLimit config = properties.getRateLimit();
        if (!config.isEnabled()) {
            return true;
        }
        Object userId = request.getAttribute("userId");
        if (!(userId instanceof Long studentId)) {
            // 未登录请求已由 AuthInterceptor 拦掉，这里不重复处理
            return true;
        }
        if (buckets.size() > CLEANUP_THRESHOLD) {
            evictIdle();
        }
        if (!tryAcquire(studentId, config)) {
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS.getCode(),
                    "选课请求过于频繁，请稍等几秒再试");
        }
        return true;
    }

    private boolean tryAcquire(Long key, CourseSelectionProperties.RateLimit config) {
        int capacity = Math.max(config.getCapacity(), 1);
        int refillSeconds = Math.max(config.getRefillSeconds(), 1);
        long now = System.nanoTime();

        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(capacity, now));
        synchronized (bucket) {
            // 按流逝时间线性补充令牌
            long elapsed = now - bucket.lastRefillNanos;
            if (elapsed > 0) {
                double refill = (double) elapsed / 1_000_000_000L * capacity / refillSeconds;
                bucket.tokens = Math.min(capacity, bucket.tokens + refill);
                bucket.lastRefillNanos = now;
                bucket.lastAccessNanos = now;
            }
            if (bucket.tokens < 1) {
                return false;
            }
            bucket.tokens -= 1;
            return true;
        }
    }

    private void evictIdle() {
        long threshold = System.nanoTime() - IDLE_NANOS;
        buckets.entrySet().removeIf(entry -> entry.getValue().lastAccessNanos < threshold);
    }

    private static final class Bucket {
        private double tokens;
        private long lastRefillNanos;
        private long lastAccessNanos;

        private Bucket(int capacity, long now) {
            this.tokens = capacity;
            this.lastRefillNanos = now;
            this.lastAccessNanos = now;
        }
    }
}
