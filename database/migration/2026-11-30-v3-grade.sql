-- =============================================================================
-- 迁移：v2 → v3
--
-- 内容：
--   1. 新增 course_grade 成绩表
--   2. 先修课判定从「是否存在有效选课记录」改为「是否存在 ≥ 及格线的成绩」
--
-- 幂等：CREATE TABLE IF NOT EXISTS，可以反复执行。
-- 执行：mysql -u root -p course_system < 2026-11-30-v3-grade.sql
--
-- 注意：
--   · 本脚本不回填历史成绩。把「已选课」当成「已修」会伪造成绩，所以宁可留空，
--     由教务端按真实成绩录入。
--   · 迁移后，原先靠「已选过先修课」才满足条件的选课会不再满足；已产生的选课记录不受影响，
--     只影响之后的选课校验。
-- =============================================================================

USE course_system;

CREATE TABLE IF NOT EXISTS course_grade (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '学生ID（user.id）',
    course_id BIGINT UNSIGNED NOT NULL COMMENT '课程ID',
    term VARCHAR(32) NOT NULL DEFAULT '' COMMENT '学期，如 2025-2026-1；为空表示未标注',
    score DECIMAL(5, 1) NOT NULL COMMENT '百分制成绩',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '录入时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_grade_student_course_term (student_id, course_id, term),
    KEY idx_grade_student_course (student_id, course_id, score),
    KEY idx_grade_course_id (course_id),
    CONSTRAINT fk_grade_student FOREIGN KEY (student_id) REFERENCES `user` (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_grade_course FOREIGN KEY (course_id) REFERENCES course (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_grade_score CHECK (score >= 0 AND score <= 100)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '课程成绩表';

-- 校验
SELECT COUNT(*) AS grade_rows FROM course_grade;
SHOW INDEX FROM course_grade;

-- -----------------------------------------------------------------------------
-- 回滚：
--   DROP TABLE IF EXISTS course_grade;
-- -----------------------------------------------------------------------------
