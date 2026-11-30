-- =============================================================================
-- v8：重修留痕
--
-- 背景：重修本身不需要新表 —— 同一门课在不同学期是不同的 course 记录（不同 id），
--       原有的 active_key = studentId-courseId 天然允许跨学期重选。
--       真正缺的是「这次选课是不是重修」这个事实，它决定了：
--         1. 已及格还能不能刷分（策略开关要拦得住）
--         2. 成绩单上要标第几次修读
--         3. 已修学分不能因为重修被重复累加
--       前两条靠 enrollment.retake 留痕（选课当时的快照），第三条靠统计口径按课程编号去重。
--
-- 为什么不实时算：重修判定依赖「选课那一刻的成绩」，之后教务删改成绩不应改变历史记录的性质，
--                 否则审计时无法解释「当时为什么允许他选」。所以选课时落库，不在展示时回算。
--
-- 幂等：可重复执行。执行后在「已选课程」里能看到重修标记，历史记录默认 0（未标记）。
-- =============================================================================

USE course_system;

SET @has_col := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'enrollment' AND COLUMN_NAME = 'retake'
);

SET @ddl := IF(@has_col = 0,
    'ALTER TABLE enrollment ADD COLUMN retake TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否重修：选课时该课程编号已有成绩记录'' AFTER status',
    'SELECT ''enrollment.retake 已存在，跳过'' AS msg');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 回填：选课时间晚于该学生同一课程编号的更早成绩录入时间，说明是重修后选的课。
-- 只回填「确实有更早成绩」的行，其余保持 0，不会把首次修读误标成重修。
UPDATE enrollment e
    JOIN course c ON c.id = e.course_id
    JOIN (
        SELECT g.student_id, c2.course_code, MIN(g.created_at) AS first_graded_at
        FROM course_grade g JOIN course c2 ON c2.id = g.course_id
        GROUP BY g.student_id, c2.course_code
    ) t ON t.student_id = e.student_id AND t.course_code = c.course_code
SET e.retake = 1
WHERE e.retake = 0
  AND t.first_graded_at < e.created_at;

-- 校验：标为重修的行数应与「存在历史成绩的选课」基本一致
SELECT COUNT(*) AS retake_rows FROM enrollment WHERE retake = 1;

-- 回滚（如需）：
--   ALTER TABLE enrollment DROP COLUMN retake;
