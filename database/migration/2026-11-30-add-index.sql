-- ============================================================
-- 增量升级脚本：为已有库补充查询索引
-- 适用：已经用旧版 init.sql 建过库的环境（新库直接用 init.sql 即可，无需执行本文件）
-- 执行前可先确认索引是否已存在，避免重复添加报 1061：
--   SHOW INDEX FROM course WHERE Key_name = 'idx_course_status_department';
--   SHOW INDEX FROM enrollment WHERE Key_name = 'idx_enrollment_student_status';
-- ============================================================

USE course_system;

-- 课程列表：按院系筛选 + 只看开放课程的组合条件
ALTER TABLE course
    ADD INDEX idx_course_status_department (status, department);

-- 「我的已选课程 / 我的课表」：按学生 + 状态取 course_id，可走覆盖索引免回表
ALTER TABLE enrollment
    ADD INDEX idx_enrollment_student_status (student_id, status, course_id);
