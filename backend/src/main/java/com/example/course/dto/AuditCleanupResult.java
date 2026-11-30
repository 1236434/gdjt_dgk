package com.example.course.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计清理结果。管理员手动触发清理后需要知道「到底删了多少、按什么时间线删的」，
 * 只返回一个数字（比如 HTTP 204）等于让人去猜。
 */
@Data
public class AuditCleanupResult {

    /** 本次实际使用的保留期（天）。0 表示配置为永久保留，没有删除任何数据 */
    private int retentionDays;

    /** 早于这个时间的记录会被删除；保留期为 0 时为空 */
    private LocalDateTime threshold;

    /** 实际删除条数 */
    private long deleted;
}
