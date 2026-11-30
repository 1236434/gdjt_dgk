-- =============================================================================
-- 迁移：v3 → v4
--
-- 内容：
--   1. user.status  账号启用状态（1-启用 / 0-禁用），禁用后不能登录、已登录 token 立即失效
--   2. user.created_at 账号创建时间，供用户管理列表展示
--
-- 幂等：先查 information_schema，列已存在则跳过，可以反复执行。
-- 执行：mysql -u root -p course_system < 2026-11-30-v4-user-status.sql
-- 回滚：见文件末尾
-- =============================================================================

USE course_system;

-- 1. user.status --------------------------------------------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'status') = 0,
    'ALTER TABLE `user` ADD COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT ''账号状态：1-启用 / 0-禁用（禁用后不能登录，已登录 token 也立即失效）'' AFTER department',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. user.created_at ----------------------------------------------------------
SET @sql := IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'created_at') = 0,
    'ALTER TABLE `user` ADD COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT ''创建时间'' AFTER status',
    'DO 0');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 校验 ---------------------------------------------------------------------
SELECT id, username, role, status, created_at FROM `user` ORDER BY id;

-- -----------------------------------------------------------------------------
-- 回滚：
--   ALTER TABLE `user` DROP COLUMN created_at, DROP COLUMN status;
-- -----------------------------------------------------------------------------
