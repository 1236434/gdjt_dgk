package com.example.course.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 账号安全相关的可调策略，来自 application.yml 的 {@code security.*}。
 */
@Data
@Component
@ConfigurationProperties(prefix = "security")
public class SecurityProperties {

    private Login login = new Login();

    private Register register = new Register();

    /**
     * 学生自助注册策略。教师 / 管理员账号永远不能自助注册，只能由教务创建。
     */
    @Data
    public static class Register {

        /** 是否开放学生自助注册 */
        private boolean enabled = true;

        /**
         * 注册后是否需要管理员审核。为 true 时新账号 status = 0（禁用），
         * 管理员在「用户管理」里启用后才能登录——教务场景里通常需要这一道人工核验。
         */
        private boolean requiresApproval = false;

        /** 新账号的默认院系，注册时没填就落到这里 */
        private String defaultDepartment = "未分配";
    }

    @Data
    public static class Login {

        /** 连续失败多少次后锁定账号（按账号 + 来源无关，单实例内存计数） */
        private int maxFailures = 5;

        /** 锁定持续分钟数 */
        private int lockMinutes = 10;
    }
}
