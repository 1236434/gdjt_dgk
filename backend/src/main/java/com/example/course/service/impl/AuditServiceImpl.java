package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.course.common.AuditAction;
import com.example.course.common.PageResult;
import com.example.course.dto.AuditLogView;
import com.example.course.entity.AuditLog;
import com.example.course.mapper.AuditLogMapper;
import com.example.course.security.AuditContext;
import com.example.course.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private static final int MAX_PAGE_SIZE = 100;

    /** 与 audit_log.detail 的长度一致 */
    private static final int MAX_DETAIL_LENGTH = 500;

    private static final String SYSTEM_OPERATOR = "system";

    private final AuditLogMapper auditLogMapper;

    /**
     * 审计开关。默认开启；测试环境关掉，避免每跑一次测试就往库里堆一批假记录。
     * 个别部署如果不想留审计（例如纯演示环境），也可以用 AUDIT_ENABLED=false 关掉。
     */
    @Value("${audit.enabled:true}")
    private boolean enabled;

    /**
     * 用独立事务写审计：业务事务里如果后面还有语句失败并回滚，审计不该跟着消失；
     * 反过来审计表万一不可用，也不能把业务事务拖成「rollback only」。
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void record(String action, String targetType, Long targetId, String detail) {
        if (!enabled) {
            return;
        }
        try {
            AuditContext.Operator operator = AuditContext.get();
            AuditLog entry = new AuditLog();
            entry.setOperatorId(operator == null ? null : operator.id());
            entry.setOperatorName(operator == null ? SYSTEM_OPERATOR : operator.username());
            entry.setOperatorRole(operator == null ? "" : operator.role());
            entry.setIp(operator == null ? "" : operator.ip());
            entry.setAction(action);
            entry.setTargetType(targetType == null ? "" : targetType);
            entry.setTargetId(targetId);
            entry.setDetail(truncate(detail));
            auditLogMapper.insert(entry);
        } catch (Exception e) {
            // 审计是旁路能力：写不进去只留痕到应用日志，不影响已经成功的业务操作
            log.warn("写审计日志失败 action={} targetId={} detail={}", action, targetId, detail, e);
        }
    }

    @Override
    public PageResult<AuditLogView> list(String keyword, String action, LocalDate from, LocalDate to,
                                        int pageNum, int pageSize) {
        int safeSize = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);
        LambdaQueryWrapper<AuditLog> query = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            query.and(wrapper -> wrapper.like(AuditLog::getOperatorName, trimmed)
                    .or().like(AuditLog::getDetail, trimmed));
        }
        if (StringUtils.hasText(action)) {
            query.eq(AuditLog::getAction, action.trim());
        }
        if (from != null) {
            query.ge(AuditLog::getCreatedAt, from.atStartOfDay());
        }
        if (to != null) {
            // 用 < 次日零点，避免 23:59:59 之后的毫秒级数据被漏掉
            query.lt(AuditLog::getCreatedAt, to.plusDays(1).atStartOfDay());
        }
        query.orderByDesc(AuditLog::getCreatedAt).orderByDesc(AuditLog::getId);

        Page<AuditLog> page = auditLogMapper.selectPage(new Page<>(Math.max(pageNum, 1), safeSize), query);
        List<AuditLogView> records = page.getRecords().stream()
                .map(AuditLogView::from)
                .collect(Collectors.toList());
        return PageResult.of(page, records);
    }

    @Override
    public Map<String, String> actions() {
        return new LinkedHashMap<>(AuditAction.labels());
    }

    private String truncate(String detail) {
        if (detail == null) {
            return "";
        }
        return detail.length() <= MAX_DETAIL_LENGTH ? detail : detail.substring(0, MAX_DETAIL_LENGTH);
    }
}
