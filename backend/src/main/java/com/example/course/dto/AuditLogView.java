package com.example.course.dto;

import com.example.course.common.AuditAction;
import com.example.course.entity.AuditLog;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计记录对外视图。
 *
 * <p>直接带上 {@code actionLabel}，前端不用再维护一份「编码 → 中文」的映射，
 * 后端加了新操作类型前端自动能显示。
 */
@Data
public class AuditLogView {

    private Long id;

    private Long operatorId;

    private String operatorName;

    private String operatorRole;

    private String action;

    private String actionLabel;

    private String targetType;

    private Long targetId;

    private String detail;

    private String ip;

    private LocalDateTime createdAt;

    public static AuditLogView from(AuditLog log) {
        AuditLogView view = new AuditLogView();
        view.setId(log.getId());
        view.setOperatorId(log.getOperatorId());
        view.setOperatorName(log.getOperatorName());
        view.setOperatorRole(log.getOperatorRole());
        view.setAction(log.getAction());
        view.setActionLabel(AuditAction.labelOf(log.getAction()));
        view.setTargetType(log.getTargetType());
        view.setTargetId(log.getTargetId());
        view.setDetail(log.getDetail());
        view.setIp(log.getIp());
        view.setCreatedAt(log.getCreatedAt());
        return view;
    }
}
