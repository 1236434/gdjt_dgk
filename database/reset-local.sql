-- =============================================================================
-- 本地开发：清空并重建整个库
--
-- ⚠️ 危险：本脚本会 DROP 掉全部业务表，数据不可恢复。仅限本地开发环境使用，
--         执行后请依次再执行 schema.sql 和 seed.sql。
--
--   mysql -u root -p < reset-local.sql
--   mysql -u root -p < schema.sql
--   mysql -u root -p < seed.sql
-- =============================================================================

USE course_system;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS semester;
DROP TABLE IF EXISTS audit_log;
DROP TABLE IF EXISTS course_grade;
DROP TABLE IF EXISTS course_prerequisite;
DROP TABLE IF EXISTS enrollment;
DROP TABLE IF EXISTS course_schedule;
DROP TABLE IF EXISTS course;
DROP TABLE IF EXISTS `user`;
SET FOREIGN_KEY_CHECKS = 1;

SELECT '表已清空，请继续执行 schema.sql 与 seed.sql' AS next_step;
