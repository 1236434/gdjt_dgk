package com.example.course.service;

import com.example.course.common.PageResult;
import com.example.course.dto.AuditLogView;

import java.time.LocalDate;
import java.util.Map;

/**
 * 操作审计：写入 + 查询。
 */
public interface AuditService {

    /**
     * 记录一条审计。实现上不抛异常，审计失败只打日志，绝不因为记日志失败而让业务操作失败。
     *
     * @param action     操作类型，见 {@link com.example.course.common.AuditAction}
     * @param targetType 对象类型：GRADE / USER / COURSE / ACCOUNT
     * @param targetId   对象ID，可为 null
     * @param detail     可读描述
     */
    void record(String action, String targetType, Long targetId, String detail);

    /**
     * 分页查询。
     *
     * @param keyword 按操作人姓名或描述模糊匹配
     * @param action  操作类型精确匹配
     * @param from    起始日期（含）
     * @param to      结束日期（含）
     */
    PageResult<AuditLogView> list(String keyword, String action, LocalDate from, LocalDate to,
                                  int pageNum, int pageSize);

    /** 筛选下拉选项：编码 -> 中文 */
    Map<String, String> actions();
}
