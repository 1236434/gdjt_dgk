package com.example.course.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时任务开关。
 *
 * <p>目前只有审计日志按保留期清理一个任务（见 {@code AuditCleanupService}），
 * 单独放一个配置类而不是挂在启动类上：以后要关掉定时任务（例如纯读副本节点）只要不加载这个类。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
