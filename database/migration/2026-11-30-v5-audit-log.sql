-- =============================================================================
-- v5：操作审计表（audit_log）
-- 幂等：CREATE TABLE IF NOT EXISTS，可反复执行。
-- 回滚：DROP TABLE audit_log;（审计是独立表，删除不影响业务表）
-- =============================================================================

USE course_system;

CREATE TABLE IF NOT EXISTS audit_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    operator_id BIGINT UNSIGNED NULL COMMENT '操作人ID（用户删除后置空，姓名快照仍在）',
    operator_name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '操作人姓名（写入时快照）',
    operator_role VARCHAR(16) NOT NULL DEFAULT '' COMMENT '操作人角色',
    action VARCHAR(32) NOT NULL COMMENT '操作类型编码，如 GRADE_UPDATE',
    target_type VARCHAR(16) NOT NULL DEFAULT '' COMMENT '对象类型：GRADE / USER / COURSE / ACCOUNT',
    target_id BIGINT UNSIGNED NULL COMMENT '对象ID',
    detail VARCHAR(500) NOT NULL DEFAULT '' COMMENT '可读描述，如「把 张三 的数据结构成绩改为 86」',
    ip VARCHAR(45) NOT NULL DEFAULT '' COMMENT '来源IP（含 IPv6 长度）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
    PRIMARY KEY (id),
    KEY idx_audit_created_at (created_at),
    KEY idx_audit_operator (operator_id),
    KEY idx_audit_action (action)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '操作审计表';

-- 校验：表结构与索引是否就绪
SELECT COUNT(*) AS audit_log_ready
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'audit_log';
