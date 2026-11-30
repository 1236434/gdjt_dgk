package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.course.common.AuditAction;
import com.example.course.dto.AuditCleanupResult;
import com.example.course.entity.AuditLog;
import com.example.course.mapper.AuditLogMapper;
import com.example.course.service.AuditCleanupService;
import com.example.course.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditCleanupServiceImpl implements AuditCleanupService {

    /** 一次清理最多删多少批，防止「保留期配错成 1 天」时一次删空整张表 */
    private static final int MAX_ROUNDS = 100;

    private final AuditLogMapper auditLogMapper;
    private final AuditService auditService;

    /**
     * 保留天数。0 表示永久保留（默认 365 天）。
     *
     * <p>用 -1 而不是直接用 0 判断「未配置」：这样学校可以通过 AUDIT_RETENTION_DAYS=0
     * 明确表达「不要自动删审计」，语义比留空更清楚。
     */
    @Value("${audit.retention-days:365}")
    private int retentionDays;

    /** 单批删除条数：分批删避免一条 DELETE 锁表几秒、undo 日志暴涨 */
    @Value("${audit.cleanup-batch-size:1000}")
    private int batchSize;

    @Override
    @Scheduled(cron = "${audit.cleanup-cron:0 30 3 * * *}")
    @Transactional(rollbackFor = Exception.class)
    public AuditCleanupResult cleanup() {
        // 定时清理没删到数据时不留痕，否则每天的「清理 0 条」会把审计表自己撑大
        return doCleanup(retentionDays, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AuditCleanupResult cleanup(int days) {
        // 手动触发是管理员的显式操作，即使没删到数据也要留一条记录：
        // 「谁在什么时候按什么保留期点过一次清理」本身就是需要审计的信息
        return doCleanup(days, true);
    }

    private AuditCleanupResult doCleanup(int days, boolean manual) {
        AuditCleanupResult result = new AuditCleanupResult();
        result.setRetentionDays(Math.max(days, 0));
        if (days <= 0) {
            // 0 = 永久保留。不删除，但仍然返回结果，让调用方知道「不是失败，是被策略挡住了」
            log.debug("审计保留期为 0，跳过清理");
            if (manual) {
                auditService.record(AuditAction.AUDIT_CLEANUP, "AUDIT_LOG", null,
                        "手动触发审计清理，保留期配置为永久保留，未删除任何记录");
            }
            return result;
        }
        LocalDateTime threshold = LocalDate.now().minusDays(days).atStartOfDay();
        result.setThreshold(threshold);

        int size = batchSize > 0 ? batchSize : 1000;
        long total = 0;
        for (int round = 0; round < MAX_ROUNDS; round++) {
            int rows = auditLogMapper.delete(new LambdaQueryWrapper<AuditLog>()
                    .lt(AuditLog::getCreatedAt, threshold)
                    .last("LIMIT " + size));
            if (rows <= 0) {
                break;
            }
            total += rows;
            if (rows < size) {
                break;
            }
        }
        result.setDeleted(total);
        if (total > 0) {
            log.info("审计日志清理完成：删除 {} 条（{} 之前的记录，保留期 {} 天）",
                    total, threshold, days);
        }
        if (total > 0 || manual) {
            auditService.record(AuditAction.AUDIT_CLEANUP, "AUDIT_LOG", null,
                    String.format("%s：清理 %s 之前的审计日志 %d 条（保留期 %d 天）",
                            manual ? "手动清理" : "定时清理", threshold, total, days));
        }
        return result;
    }
}
