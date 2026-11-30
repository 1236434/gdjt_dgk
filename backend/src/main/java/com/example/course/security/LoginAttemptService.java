package com.example.course.security;

import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;
import com.example.course.config.SecurityProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败锁定：同一账号连续失败 N 次后锁定 M 分钟。
 *
 * <p>计数放在内存里（单实例），与选课限流保持同一取舍：够用、无额外中间件依赖；
 * 多实例部署时需要换成 Redis 计数，否则锁定会被实例数稀释。
 *
 * <p>锁定按账号维度而不是 IP：本系统是校内系统，同一出口 IP 下会有大量正常学生，
 * 按 IP 锁会误伤整间机房。
 */
@Component
@RequiredArgsConstructor
public class LoginAttemptService {

    /** 计数表过大时清理已解锁的记录，避免被随机账号撑爆内存 */
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final SecurityProperties securityProperties;
    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    /**
     * 登录前调用：账号处于锁定状态时直接拒绝，连密码都不校验。
     */
    public void checkAllowed(String username) {
        Attempt attempt = attempts.get(key(username));
        if (attempt == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (attempt.lockedUntil > now) {
            long remainingMinutes = Math.max(1, (attempt.lockedUntil - now + 59_999) / 60_000);
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS.getCode(),
                    "登录失败次数过多，请 " + remainingMinutes + " 分钟后再试");
        }
        if (attempt.lockedUntil > 0) {
            // 锁定期已过，重新开始计数
            attempts.remove(key(username));
        }
    }

    /**
     * 密码错误时调用；达到阈值后写入锁定截止时间。
     */
    public void recordFailure(String username) {
        String key = key(username);
        cleanupIfNeeded();
        attempts.compute(key, (k, old) -> {
            long now = System.currentTimeMillis();
            if (old != null && old.lockedUntil > now) {
                return old;
            }
            int failures = old == null ? 0 : old.failures;
            // 锁定期已过则重新计数
            if (old != null && old.lockedUntil > 0 && old.lockedUntil <= now) {
                failures = 0;
            }
            failures += 1;
            long lockedUntil = 0;
            if (failures >= securityProperties.getLogin().getMaxFailures()) {
                lockedUntil = now + securityProperties.getLogin().getLockMinutes() * 60_000L;
            }
            return new Attempt(failures, lockedUntil);
        });
    }

    /**
     * 登录成功后清零。
     */
    public void reset(String username) {
        attempts.remove(key(username));
    }

    private void cleanupIfNeeded() {
        if (attempts.size() <= CLEANUP_THRESHOLD) {
            return;
        }
        long now = System.currentTimeMillis();
        attempts.entrySet().removeIf(entry -> entry.getValue().lockedUntil > 0
                && entry.getValue().lockedUntil <= now);
    }

    private String key(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    private static final class Attempt {

        private final int failures;

        private final long lockedUntil;

        private Attempt(int failures, long lockedUntil) {
            this.failures = failures;
            this.lockedUntil = lockedUntil;
        }
    }
}
