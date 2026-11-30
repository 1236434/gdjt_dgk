package com.example.course.controller;

import com.example.course.common.BusinessException;
import com.example.course.common.PageResult;
import com.example.course.common.Result;
import com.example.course.common.ResultCode;
import com.example.course.dto.AuditCleanupResult;
import com.example.course.dto.AuditLogView;
import com.example.course.service.AuditCleanupService;
import com.example.course.service.AuditService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

/**
 * 操作审计查询。只有管理员能看：审计内容本身包含成绩、账号等敏感信息。
 */
@Validated
@Tag(name = "教务 · 操作审计", description = "查询谁在什么时候改了什么")
@RestController
@RequestMapping("/admin/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditService auditService;
    private final AuditCleanupService auditCleanupService;

    @GetMapping
    public Result<PageResult<AuditLogView>> list(
            @RequestAttribute("role") String operatorRole,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码不能小于 1") Integer pageNum,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "每页条数不能小于 1")
            @Max(value = 100, message = "每页条数不能超过 100") Integer pageSize) {
        requireAdmin(operatorRole);
        return Result.ok(auditService.list(keyword, action, from, to, pageNum, pageSize));
    }

    /** 操作类型下拉选项 */
    @GetMapping("/actions")
    public Result<Map<String, String>> actions(@RequestAttribute("role") String operatorRole) {
        requireAdmin(operatorRole);
        return Result.ok(auditService.actions());
    }

    /**
     * 手动触发审计日志清理。
     *
     * <p>日常清理由定时任务在凌晨跑，这个接口是给「刚改完保留期想立刻生效」或
     * 「库快满了要临时多删一些」用的。{@code days} 不传则用配置的保留期。
     */
    @PostMapping("/cleanup")
    public Result<AuditCleanupResult> cleanup(
            @RequestAttribute("role") String operatorRole,
            @RequestParam(required = false) @Min(value = 0, message = "保留天数不能为负数")
            @Max(value = 3650, message = "保留天数不能超过 3650") Integer days) {
        requireAdmin(operatorRole);
        return Result.ok(days == null ? auditCleanupService.cleanup() : auditCleanupService.cleanup(days));
    }

    private void requireAdmin(String role) {
        if (!"admin".equals(role)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "仅管理员可查看操作审计");
        }
    }
}
