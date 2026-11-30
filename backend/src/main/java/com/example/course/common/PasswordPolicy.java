package com.example.course.common;

/**
 * 密码复杂度策略。
 *
 * <p>要求 8~32 位、不含空白，且**同时包含字母和数字**。纯数字（如学号、生日）和纯字母
 * （如姓名拼音）都是常见的弱口令，这里一并挡掉。
 *
 * <p>两处生效：
 * <ul>
 *   <li>DTO 上的 {@code @Pattern}——接口层提前拦，报错信息由 Bean Validation 给出；</li>
 *   <li>Service 里的 {@link #requireValid}——防止有人绕过 Controller 直接调 Service
 *       （测试、定时任务、后续内部接口）时漏掉校验。</li>
 * </ul>
 *
 * <p>注意：只约束「新设置的密码」。历史账号的弱口令仍可正常登录，避免升级后把人锁在门外；
 * 管理员重置或用户自己改密码时才要求达到新标准。
 */
public final class PasswordPolicy {

    /** 8~32 位、无空白、至少一个字母和一个数字。 */
    public static final String REGEX = "^(?=.*[A-Za-z])(?=.*\\d)\\S{8,32}$";

    public static final String MESSAGE = "密码需 8~32 位，且同时包含字母和数字";

    private PasswordPolicy() {
    }

    /**
     * 校验明文密码，不符合策略时抛 400。
     *
     * @param rawPassword 明文密码
     */
    public static void requireValid(String rawPassword) {
        if (rawPassword == null || !rawPassword.matches(REGEX)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), MESSAGE);
        }
    }
}
