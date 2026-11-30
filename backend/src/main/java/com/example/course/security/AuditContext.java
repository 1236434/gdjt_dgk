package com.example.course.security;

/**
 * 当前请求的操作人上下文。
 *
 * <p>审计需要在「成绩 / 账号 / 课程」等各处写入点拿到操作人，但把 operatorId 一路加到
 * 每个 Service 方法签名上会污染业务接口（而且很多方法本身不需要这个参数）。
 * 这里用 ThreadLocal 由 {@link AuthInterceptor} 在鉴权通过后放入，请求结束时清掉。
 *
 * <p><b>必须清理</b>：Tomcat 线程是复用的，不清理会把上一个请求的操作人带到下一个请求，
 * 造成审计张冠李戴。因此 {@link AuthInterceptor#afterCompletion} 里务必调用 {@link #clear()}。
 */
public final class AuditContext {

    /** 一次请求的操作人快照 */
    public record Operator(Long id, String username, String role, String ip) {
    }

    private static final ThreadLocal<Operator> HOLDER = new ThreadLocal<>();

    private AuditContext() {
    }

    public static void set(Operator operator) {
        HOLDER.set(operator);
    }

    /** 可能为 null（例如定时任务、单元测试直接调 Service） */
    public static Operator get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
