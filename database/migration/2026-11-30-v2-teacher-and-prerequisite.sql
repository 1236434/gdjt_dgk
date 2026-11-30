-- =============================================================================
-- 迁移：v1 → v2
--
-- 内容：
--   1. course 增加 teacher_id（授课教师绑定系统账号），并回填历史数据
--   2. course 增加 deleted 软删除标记，唯一键改为 (course_code, deleted)
--   3. 新增 course_prerequisite 先修课程关系表
--   4. user 增加 role 索引
--
-- 幂等：每一步都先查 information_schema，已存在则跳过，可以反复执行。
-- 执行：mysql -u root -p course_system < 2026-11-30-v2-teacher-and-prerequisite.sql
-- 回滚：见文件末尾（仅结构，不还原数据）
-- =============================================================================

USE course_system;

-- 1.1 course.teacher_id -------------------------------------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND COLUMN_NAME = 'teacher_id') = 0,
    'ALTER TABLE course ADD COLUMN teacher_id BIGINT UNSIGNED DEFAULT NULL COMMENT ''授课教师 user.id；为空表示尚未绑定系统账号'' AFTER teacher',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1.2 course 索引 + 外键 ------------------------------------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND INDEX_NAME = 'idx_course_teacher_id') = 0,
    'ALTER TABLE course ADD KEY idx_course_teacher_id (teacher_id)',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course'
        AND CONSTRAINT_NAME = 'fk_course_teacher') = 0,
    'ALTER TABLE course ADD CONSTRAINT fk_course_teacher FOREIGN KEY (teacher_id) REFERENCES `user` (id) ON DELETE SET NULL ON UPDATE CASCADE',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2.1 course.deleted ----------------------------------------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course' AND COLUMN_NAME = 'deleted') = 0,
    'ALTER TABLE course ADD COLUMN deleted BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT ''软删除标记：0-未删除；删除时写入本行 id'' AFTER status',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2.2 唯一键 uk_course_code 从 (course_code) 改为 (course_code, deleted) ------
--     删除课程后课程编号需要可以被复用，同时未删除的课程编号仍必须唯一。
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'course'
        AND INDEX_NAME = 'uk_course_code') < 2,
    'ALTER TABLE course DROP INDEX uk_course_code, ADD UNIQUE KEY uk_course_code (course_code, deleted)',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 先修课程关系表 -----------------------------------------------------------
--    「不能以自己为先修课」与环路检测在服务层实现：MySQL 不允许在参与
--    ON DELETE CASCADE 外键的列上再建 CHECK 约束。
CREATE TABLE IF NOT EXISTS course_prerequisite (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    course_id BIGINT UNSIGNED NOT NULL COMMENT '课程ID',
    prerequisite_course_id BIGINT UNSIGNED NOT NULL COMMENT '先修课程ID',
    PRIMARY KEY (id),
    UNIQUE KEY uk_prerequisite (course_id, prerequisite_course_id),
    KEY idx_prerequisite_target (prerequisite_course_id),
    CONSTRAINT fk_prerequisite_course FOREIGN KEY (course_id) REFERENCES course (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_prerequisite_pre FOREIGN KEY (prerequisite_course_id) REFERENCES course (id) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '课程先修关系表';

-- 4. user.role 索引 -----------------------------------------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND INDEX_NAME = 'idx_user_role') = 0,
    'ALTER TABLE `user` ADD KEY idx_user_role (role)',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5. 回填 teacher_id：按「姓名相同且角色为教师」匹配 --------------------------
--    同名教师会被匹配到同一账号，回填后请在教务端确认一次归属关系。
UPDATE course c
    JOIN `user` u ON u.name = c.teacher AND u.role = 'teacher'
SET c.teacher_id = u.id
WHERE c.teacher_id IS NULL;

-- 6. 校验 ---------------------------------------------------------------------
SELECT COUNT(*) AS course_without_teacher_id FROM course WHERE teacher_id IS NULL AND deleted = 0;
SELECT COUNT(*) AS prerequisite_rows FROM course_prerequisite;
SHOW INDEX FROM course WHERE Key_name IN ('uk_course_code', 'idx_course_teacher_id');

-- -----------------------------------------------------------------------------
-- 回滚（仅结构）：
--   ALTER TABLE course DROP FOREIGN KEY fk_course_teacher;
--   ALTER TABLE course DROP INDEX idx_course_teacher_id, DROP COLUMN teacher_id, DROP COLUMN deleted;
--   ALTER TABLE course DROP INDEX uk_course_code, ADD UNIQUE KEY uk_course_code (course_code);
--   DROP TABLE IF EXISTS course_prerequisite;
--   ALTER TABLE `user` DROP INDEX idx_user_role;
-- -----------------------------------------------------------------------------
