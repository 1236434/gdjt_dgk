package com.example.course.service;

import com.example.course.dto.AuditCleanupResult;

/**
 * 审计日志的保留策略。
 *
 * <p>audit_log 是纯追加表，只要有人改成绩、改账号就会长一行。学校跑两三年后它会成为库里最大的表，
 * 备份变慢、按时间翻页变慢。这里按保留期定期裁剪，保留多久取决于合规要求，所以做成配置项而不是写死。
 */
public interface AuditCleanupService {

    /**
     * 按配置的保留期清理。
     *
     * @return 清理结果；保留期为 0（永久保留）时 deleted 为 0
     */
    AuditCleanupResult cleanup();

    /**
     * 手动清理，指定保留期。
     *
     * @param retentionDays 保留最近多少天，0 表示永久保留（不删除）
     */
    AuditCleanupResult cleanup(int retentionDays);
}
