-- =============================================================================
-- 迁移：v5 → v6（学期维度）
--
-- 内容：
--   1. course.term 开课学期，如 2025-2026-1
--   2. 唯一键 uk_course_code 改为 uk_course_code_term（course_code, term, deleted）
--      —— 同一门课可以在不同学期重复开设，课程编号不再全局唯一
--
-- 幂等：列 / 索引先查 information_schema，存在则跳过，可以反复执行。
-- 执行：mysql -u root -p course_system < 2026-11-30-v6-term.sql
--
-- 注意：回填用的默认学期要和后端配置 course.selection.current-term 一致，
--       线上环境请把下面的 '2025-2026-1' 换成实际学期后再执行。
-- 回滚：见文件末尾
-- =============================================================================

USE course_system;

-- 1. course.term ---------------------------------------------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND COLUMN_NAME = 'term') = 0,
    'ALTER TABLE course ADD COLUMN term VARCHAR(20) NOT NULL DEFAULT '''' COMMENT ''开课学期，如 2025-2026-1；同一课程编号可在不同学期重复开设'' AFTER course_code',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 把历史课程回填到指定学期（已有学期的行不动） ------------------------------
--    空学期在业务上等于「未标注」，选课与课表都会把它当作当前学期，但回填后语义更清晰
UPDATE course SET term = '2025-2026-1' WHERE term = '' OR term IS NULL;

-- 3. 唯一键：course_code → (course_code, term, deleted) ------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND INDEX_NAME = 'uk_course_code') > 0,
    'ALTER TABLE course DROP INDEX uk_course_code',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND INDEX_NAME = 'uk_course_code_term') = 0,
    'ALTER TABLE course ADD UNIQUE KEY uk_course_code_term (course_code, term, deleted)',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND INDEX_NAME = 'idx_course_term') = 0,
    'ALTER TABLE course ADD KEY idx_course_term (term)',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 4. 校验 ---------------------------------------------------------------------
SELECT term, COUNT(*) AS courses FROM course WHERE deleted = 0 GROUP BY term ORDER BY term DESC;
SHOW INDEX FROM course WHERE Key_name IN ('uk_course_code', 'uk_course_code_term', 'idx_course_term');

-- -----------------------------------------------------------------------------
-- 回滚（先确认同编号同学期没有重复课程，否则唯一键会加不上）：
--   ALTER TABLE course DROP INDEX uk_course_code_term;
--   ALTER TABLE course DROP INDEX idx_course_term;
--   ALTER TABLE course ADD UNIQUE KEY uk_course_code (course_code, deleted);
--   ALTER TABLE course DROP COLUMN term;
-- -----------------------------------------------------------------------------
