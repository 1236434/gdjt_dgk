-- =============================================================================
-- v7 · 学期字典表
--
-- 解决两个问题：
--   1. 教务在课程表单里手打学期会打出 2025-2026-01 / 2025-2026第一学期 这类值，
--      列表排序错乱、按学期筛不到课；
--   2. 「当前学期」原本只能改环境变量并重启后端，教务换学期要等运维。
--
-- 执行方式：mysql -u root -p course_system < 2026-11-30-v7-semester.sql
-- 可重复执行（建表用 IF NOT EXISTS，回填用 INSERT IGNORE）。
--
-- 执行后**重启后端**：启动时会把「当前学期」对齐到库里标记为 is_current 的那一行。
-- 如果库里还没有任何当前学期标记，会优先采用配置 course.selection.current-term 的值。
-- =============================================================================

USE course_system;

CREATE TABLE IF NOT EXISTS semester (
    term VARCHAR(20) NOT NULL COMMENT '学期编码，如 2025-2026-1（主键）',
    name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '展示名称，留空由应用按编码生成',
    start_date DATE DEFAULT NULL COMMENT '学期开始日期（仅展示）',
    end_date DATE DEFAULT NULL COMMENT '学期结束日期（仅展示）',
    is_current TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否当前学期：全表最多一行为 1',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (term),
    KEY idx_semester_current (is_current)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '学期字典表';

-- 把课程表里已经出现的学期补登记进字典。
-- 名称按 2025-2026-1 → 2025-2026 学年第 1 学期 生成；不符合格式的 term 也会被登记，
-- 只是在学期管理页里显示原值，便于人工发现并修正。
INSERT IGNORE INTO semester (term, name, is_current)
SELECT DISTINCT
       c.term,
       CONCAT(SUBSTRING(c.term, 1, 9), ' 学年第 ', SUBSTRING(c.term, 11), ' 学期'),
       0
FROM course c
WHERE c.term IS NOT NULL AND c.term <> '';

-- 回填检查：下面两条应该是「学期数 / 有当前学期标记的行数」。
-- 若「当前学期标记数」为 0，重启后端即可自动补上（会采用配置里的 current-term）。
SELECT COUNT(*) AS semester_count FROM semester;
SELECT COUNT(*) AS current_marked FROM semester WHERE is_current = 1;
SELECT term, name, start_date, end_date, is_current FROM semester ORDER BY term DESC;

-- ---------------------------------------------------------------------------
-- 回滚（谨慎）：这张表只被应用读取，删掉不影响课程 / 选课 / 成绩数据，
-- 但「当前学期」会退回读配置项 course.selection.current-term。
--   DROP TABLE IF EXISTS semester;
-- ---------------------------------------------------------------------------
