package com.example.course.security;

import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 注册接口的来源限流：同一 IP 每小时最多成功发起 {@value #MAX_PER_HOUR} 次注册请求。
 *
 * <p>开放注册等于给公网一个写库入口，没有限流的话几秒钟就能灌进几千个垃圾账号。
 * 这里只在内存里按 IP 计数，和选课限流一样是单实例方案：多副本部署时需要换成 Redis，
 * 但即使多副本，单实例内的阈值仍然成立，只是总阈值按副本数放大。
 */
@Component
public class RegisterGuard {

    /** 每 IP 每小时允许的注册次数 */
    private static final int MAX_PER_HOUR = 5;

    private static final long WINDOW_MILLIS = 60 * 60 * 1000L;

    /** 超过这个条目数就顺手清理过期 IP，避免长期运行后 Map 无限增长 */
    private static final int CLEANUP_THRESHOLD = 5_000;

    private final Map<String, ConcurrentLinkedDeque<Long>> hits = new ConcurrentHashMap<>();

    private final AtomicInteger size = new AtomicInteger();

    /**
     * 校验并计入一次注册尝试，超限抛 429。
     */
    public void checkAndRecord(String ip) {
        if (ip == null || ip.isBlank()) {
            ip = "unknown";
        }
        long now = System.currentTimeMillis();
        ConcurrentLinkedDeque<Long> times = hits.computeIfAbsent(ip, key -> {
            size.incrementAndGet();
            return new ConcurrentLinkedDeque<>();
        });
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() > WINDOW_MILLIS) {
                times.pollFirst();
            }
            if (times.size() >= MAX_PER_HOUR) {
                throw new BusinessException(ResultCode.TOO_MANY_REQUESTS.getCode(),
                        "注册过于频繁，请稍后再试（同一网络每小时最多 " + MAX_PER_HOUR + " 次）");
            }
            times.addLast(now);
        }
        if (size.get() > CLEANUP_THRESHOLD) {
            cleanup(now);
        }
    }

    private void cleanup(long now) {
        hits.forEach((ip, times) -> {
            Long last = times.peekLast();
            if (last != null && now - last > WINDOW_MILLIS) {
                if (hits.remove(ip, times)) {
                    size.decrementAndGet();
                }
            }
        });
    }
}
