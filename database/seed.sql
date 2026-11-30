-- =============================================================================
-- 线上选课系统 · 演示数据
--
-- 只用于本地开发 / 演示环境，生产环境不要执行（账号密码是公开的 123456）。
-- 全部使用 INSERT IGNORE + 固定主键，重复执行不会报错、也不会覆盖已有数据。
-- =============================================================================

USE course_system;

-- 初始账号（密码均为 123456 的 BCrypt 哈希）
-- 主键与既有开发库保持一致：1-学生 / 2-教师 / 3-管理员，方便迁移脚本按 id 回填
INSERT IGNORE INTO `user` (id, username, password, name, role, department) VALUES
    (1, 'student1', '$2a$10$Ff5PzQHVxLFo7bWo9SkhaewsfJbrppZoTbLDeMOm4mlgerrJPrDSe', '测试学生', 'student', '计算机学院'),
    (2, 'teacher1', '$2a$10$Ff5PzQHVxLFo7bWo9SkhaewsfJbrppZoTbLDeMOm4mlgerrJPrDSe', '张老师', 'teacher', '计算机学院'),
    (3, 'admin', '$2a$10$Ff5PzQHVxLFo7bWo9SkhaewsfJbrppZoTbLDeMOm4mlgerrJPrDSe', '管理员', 'admin', '信息中心'),
    -- 额外的演示账号，让看板 / 用户名册有多个角色与院系
    (4, 'student2', '$2a$10$Ff5PzQHVxLFo7bWo9SkhaewsfJbrppZoTbLDeMOm4mlgerrJPrDSe', '李同学', 'student', '计算机学院'),
    (5, 'student3', '$2a$10$Ff5PzQHVxLFo7bWo9SkhaewsfJbrppZoTbLDeMOm4mlgerrJPrDSe', '王同学', 'student', '数学学院'),
    (6, 'teacher2', '$2a$10$Ff5PzQHVxLFo7bWo9SkhaewsfJbrppZoTbLDeMOm4mlgerrJPrDSe', '李老师', 'teacher', '计算机学院');

-- 初始课程（teacher_id 指向 teacher1 / teacher2，用于验证教师端「只看自己的课」）
-- 前 7 门是 2025-2026-1（与 course.selection.current-term 一致），后 2 门是下一学期：
-- CS101 在新学期再开一次，用来演示「同一课程编号跨学期重复开设」与历史学期查询。
INSERT IGNORE INTO course (id, course_code, term, name, teacher, teacher_id, department, credit, capacity, selected_count, status) VALUES
    (1, 'CS101', '2025-2026-1', '数据结构', '张老师', 2, '计算机学院', 3.0, 30, 0, 1),
    (2, 'CS102', '2025-2026-1', '操作系统', '李老师', 6, '计算机学院', 4.0, 20, 0, 1),
    (3, 'MATH101', '2025-2026-1', '高等数学', '王老师', NULL, '数学学院', 5.0, 40, 0, 1),
    (4, 'PE101', '2025-2026-1', '体育', '赵老师', NULL, '体育部', 1.0, 50, 0, 1),
    (5, 'CS303', '2025-2026-1', '前沿讲座', '陈老师', NULL, '计算机学院', 1.0, 10, 0, 1),
    (6, 'CS201', '2025-2026-1', '计算机网络', '李老师', 6, '计算机学院', 3.0, 25, 0, 1),
    (7, 'MATH201', '2025-2026-1', '线性代数', '王老师', NULL, '数学学院', 3.0, 35, 0, 1),
    (8, 'CS101', '2026-2027-1', '数据结构', '张老师', 2, '计算机学院', 3.0, 30, 0, 1),
    (9, 'CS401', '2026-2027-1', '编译原理', '李老师', 6, '计算机学院', 3.0, 20, 0, 1);

-- 老库可能已经有课程 2（teacher_id 为空），这里补绑定，避免种子数据与账号对不上
UPDATE course SET teacher_id = 6 WHERE id = 2 AND teacher_id IS NULL;

-- 老库升级：给还没有学期的课程补上当前学期，否则它们不属于任何学期、选课时会被拒
UPDATE course SET term = '2025-2026-1' WHERE term = '' OR term IS NULL;

INSERT IGNORE INTO course_schedule (id, course_id, day_of_week, start_section, end_section, start_week, end_week, location) VALUES
    (1, 1, 1, 1, 2, 1, 16, '教101'),
    (2, 2, 2, 3, 4, 1, 16, '教205'),
    (3, 3, 3, 1, 2, 1, 12, '教301'),
    (4, 4, 5, 5, 6, 1, 16, '操场'),
    (5, 5, 4, 7, 8, 5, 8, '报告厅'),
    (6, 6, 2, 5, 6, 1, 16, '教207'),
    (8, 8, 3, 3, 4, 1, 16, '教101'),
    (9, 9, 4, 1, 2, 1, 16, '教305'),
    (7, 7, 4, 1, 2, 1, 16, '教302');

-- 先修关系：操作系统要求先修数据结构
INSERT IGNORE INTO course_prerequisite (id, course_id, prerequisite_course_id) VALUES
    (1, 2, 1);

-- 演示成绩：student1 已修完数据结构（86 分），高等数学不及格（55 分）
-- 先修课判定只看成绩：有 ≥ 60 分的记录才算「已修」，所以要选操作系统必须先有下面这条成绩
INSERT IGNORE INTO course_grade (id, student_id, course_id, term, score) VALUES
    (1, 1, 1, '2025-2026-1', 86.0),
    (2, 1, 3, '2025-2026-1', 55.0),
    (3, 4, 1, '2025-2026-1', 92.0),
    (4, 4, 3, '2025-2026-1', 48.0),
    (5, 5, 1, '2025-2026-1', 73.0),
    (6, 5, 7, '2025-2026-1', 88.0);

-- 演示选课：多名学生、多个院系，供看板与名单页展示
INSERT IGNORE INTO enrollment (id, student_id, course_id, status, created_at, active_key) VALUES
    (101, 4, 1, 1, NOW(), '4-1'),
    (102, 4, 3, 1, NOW(), '4-3'),
    (103, 4, 6, 1, NOW(), '4-6'),
    (104, 5, 1, 1, NOW(), '5-1'),
    (105, 5, 7, 1, NOW(), '5-7'),
    (106, 5, 4, 1, NOW(), '5-4'),
    (107, 1, 6, 1, NOW(), '1-6');

-- 已选人数以有效选课记录为准，避免种子数据里 selected_count 与名单对不上
UPDATE course c
SET c.selected_count = (
    SELECT COUNT(*) FROM enrollment e WHERE e.course_id = c.id AND e.status = 1
);

-- 课程上的教师姓名是冗余副本（列表直接展示它，不再 JOIN 用户表），以账号表的姓名为准
UPDATE course c
    JOIN `user` u ON c.teacher_id = u.id
SET c.teacher = u.name
WHERE c.teacher <> u.name;

-- 学期字典：演示数据覆盖两个学期，当前学期为 2025-2026-1。
-- 起止日期只是演示值，真实部署请在「学期管理」页按校历改。
-- 用 INSERT IGNORE：重复执行不会把管理员已经切走的「当前学期」改回来。
INSERT IGNORE INTO semester (term, name, start_date, end_date, is_current) VALUES
    ('2025-2026-1', '2025-2026 学年第 1 学期', '2025-09-01', '2026-01-18', 1),
    ('2026-2027-1', '2026-2027 学年第 1 学期', '2026-09-01', '2027-01-17', 0);
