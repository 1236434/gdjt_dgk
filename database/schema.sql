-- =============================================================================
-- 线上选课系统 · 数据库结构（MySQL 8.0.16+）
--
-- 本脚本只负责建表，不删表、不写入演示数据，可以安全地在生产库上重复执行。
--   · 全新安装：mysql -u root -p < schema.sql && mysql -u root -p < seed.sql
--   · 已有库升级：执行 database/migration/ 下对应的迁移脚本
--   · 本地清库重来：mysql -u root -p < reset-local.sql（会删除全部表，仅限本地）
--
-- 之所以把删表语句拆出去：原先 init.sql 开头是 DROP TABLE，
-- 生产环境误执行一次就是清库事故。
-- =============================================================================

CREATE DATABASE IF NOT EXISTS course_system
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE course_system;

-- 1. 用户表 -------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user` (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    username VARCHAR(64) NOT NULL COMMENT '登录账号',
    password VARCHAR(255) NOT NULL COMMENT '密码（BCrypt 加密存储）',
    name VARCHAR(64) NOT NULL COMMENT '姓名',
    role VARCHAR(20) NOT NULL DEFAULT 'student' COMMENT '角色：student-学生 / teacher-教师 / admin-管理员',
    department VARCHAR(100) DEFAULT NULL COMMENT '所属院系',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '账号状态：1-启用 / 0-禁用（禁用后不能登录，已登录 token 也立即失效）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username),
    -- 教务端选择授课教师、按姓名回填 teacher_id 时都要按角色过滤
    KEY idx_user_role (role)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户表';

-- 2. 课程表 -------------------------------------------------------------------
-- deleted：软删除标记。0 表示正常；删除时写入本行 id。
-- 唯一键因此设计为 (course_code, deleted)：未删除的课程编号仍然唯一，
-- 而删除后课程编号可以被重新使用，同时历史选课记录不会因物理删除而消失。
CREATE TABLE IF NOT EXISTS course (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    course_code VARCHAR(32) NOT NULL COMMENT '课程编号',
    term VARCHAR(20) NOT NULL DEFAULT '' COMMENT '开课学期，如 2025-2026-1；同一课程编号可在不同学期重复开设',
    name VARCHAR(100) NOT NULL COMMENT '课程名称',
    teacher VARCHAR(64) NOT NULL COMMENT '授课教师姓名（冗余存储，列表直接展示）',
    teacher_id BIGINT UNSIGNED DEFAULT NULL COMMENT '授课教师 user.id；为空表示尚未绑定系统账号',
    department VARCHAR(100) NOT NULL COMMENT '开课院系',
    credit DECIMAL(3, 1) NOT NULL COMMENT '学分',
    capacity INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '课程容量',
    selected_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已选人数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '选课状态：1-开放 / 0-关闭',
    deleted BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除；删除时写入本行 id',
    PRIMARY KEY (id),
    -- 同一门课可以在不同学期重复开设，所以唯一性带上学期；deleted 让删除后能复用编号
    UNIQUE KEY uk_course_code_term (course_code, term, deleted),
    KEY idx_course_term (term),
    KEY idx_course_department (department),
    -- 课程列表常用组合：按院系筛选 + 只看开放课程，避免筛选时全表扫描
    KEY idx_course_status_department (status, department),
    -- 教师端「只看我授课的课程」，以及按教师维度统计
    KEY idx_course_teacher_id (teacher_id),
    CONSTRAINT fk_course_teacher FOREIGN KEY (teacher_id) REFERENCES `user` (id)
        ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '课程表';

-- 3. 课程时间安排表 -----------------------------------------------------------
CREATE TABLE IF NOT EXISTS course_schedule (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    course_id BIGINT UNSIGNED NOT NULL COMMENT '课程ID',
    day_of_week TINYINT NOT NULL COMMENT '星期：1-周一 ... 7-周日',
    start_section TINYINT NOT NULL COMMENT '开始节次',
    end_section TINYINT NOT NULL COMMENT '结束节次',
    start_week TINYINT NOT NULL COMMENT '开始周次',
    end_week TINYINT NOT NULL COMMENT '结束周次',
    location VARCHAR(100) NOT NULL COMMENT '上课地点',
    PRIMARY KEY (id),
    KEY idx_schedule_course_id (course_id),
    CONSTRAINT fk_schedule_course FOREIGN KEY (course_id) REFERENCES course (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_schedule_section CHECK (end_section >= start_section),
    CONSTRAINT chk_schedule_week CHECK (end_week >= start_week),
    CONSTRAINT chk_schedule_day CHECK (day_of_week BETWEEN 1 AND 7)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '课程时间安排表';

-- 4. 先修课程表 ---------------------------------------------------------------
-- 一条记录表示「course_id 这门课要求先修 prerequisite_course_id」。
-- 选课时按 course_grade 中的成绩判定：先修课有 ≥ 及格线（默认 60）的成绩才算已修；
-- 教务端维护时做环路检测。
-- 注意：MySQL 不允许在参与 ON DELETE CASCADE 外键的列上再建 CHECK 约束
--      （报 "needed in a foreign key constraint referential action"），
--      所以「不能以自己为先修课」和环路检测都放在服务层做。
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

-- 5. 选课记录表 ---------------------------------------------------------------
-- active_key 仅在有效选课时写入（由应用层维护），退选时置 NULL，MySQL 允许多个 NULL。
-- 唯一约束保证同一学生对同一门课最多只有一条有效记录，可兜底并发重复选课。
CREATE TABLE IF NOT EXISTS enrollment (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '学生ID（user.id）',
    course_id BIGINT UNSIGNED NOT NULL COMMENT '课程ID',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '选课状态：1-已选 / 0-已退选',
    -- 重修：同一课程编号此前已有成绩记录（跨学期重选时由选课服务写入）。
    -- 留痕而不是实时算，是因为「当时为什么允许他选」属于审计事实，不能被事后改成绩改变。
    retake TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否重修：选课时该课程编号已有成绩记录',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '选课时间',
    cancelled_at DATETIME DEFAULT NULL COMMENT '退选时间',
    active_key VARCHAR(64) DEFAULT NULL COMMENT '有效选课唯一键（应用层维护）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_enrollment_active (active_key),
    KEY idx_enrollment_student_course (student_id, course_id),
    KEY idx_enrollment_course_id (course_id),
    -- 「查我的已选课程 / 我的课表」每次都按 student_id + status 过滤并只取 course_id，
    -- 该索引可直接覆盖这条高频查询，避免回表
    KEY idx_enrollment_student_status (student_id, status, course_id),
    CONSTRAINT fk_enrollment_student FOREIGN KEY (student_id) REFERENCES `user` (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_enrollment_course FOREIGN KEY (course_id) REFERENCES course (id) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '选课记录表';

-- 6. 课程成绩表 ---------------------------------------------------------------
-- 先修课是否「已修」只看这张表：存在一条 score ≥ 及格线的记录即视为修完。
-- 同一学生同一门课每个学期一条，重修可以录入多个学期，判定时取最高分。
-- 成绩由教务端录入，学生只读；课程软删除后成绩仍保留，便于追溯。
CREATE TABLE IF NOT EXISTS course_grade (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '学生ID（user.id）',
    course_id BIGINT UNSIGNED NOT NULL COMMENT '课程ID',
    term VARCHAR(32) NOT NULL DEFAULT '' COMMENT '学期，如 2025-2026-1；为空表示未标注',
    score DECIMAL(5, 1) NOT NULL COMMENT '百分制成绩',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '录入时间',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
    PRIMARY KEY (id),
    -- 同一学生同一门课同一学期只允许一条成绩，重复录入直接报冲突
    UNIQUE KEY uk_grade_student_course_term (student_id, course_id, term),
    -- 先修课判定：按 (student_id, course_id) 找最高分
    KEY idx_grade_student_course (student_id, course_id, score),
    KEY idx_grade_course_id (course_id),
    CONSTRAINT fk_grade_student FOREIGN KEY (student_id) REFERENCES `user` (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_grade_course FOREIGN KEY (course_id) REFERENCES course (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_grade_score CHECK (score >= 0 AND score <= 100)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '课程成绩表';

-- 7. 操作审计表 ---------------------------------------------------------------
-- 记录「谁在什么时候改了什么」，覆盖成绩录入、账号启停、权限与课程变更这类敏感操作。
-- 不建外键：审计记录必须在用户被删除后依然可查，所以操作人姓名是当时的快照。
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
    -- 列表默认按时间倒序翻页
    KEY idx_audit_created_at (created_at),
    -- 按操作人追溯
    KEY idx_audit_operator (operator_id),
    -- 按操作类型筛选
    KEY idx_audit_action (action)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '操作审计表';

-- 8. 学期字典表 ---------------------------------------------------------------
-- 学期编码（2025-2026-1）本身是课程与成绩上的取值，这张表只是它的「字典 + 当前学期标记」：
--   · 教务在课程表单里只能从字典里选学期，不会打出 2025-2026-01 这类幽灵学期；
--   · 「当前学期」原本只能改环境变量并重启，现在管理员可以在学期管理页直接切换。
-- 不建外键：字典允许先于课程存在，也允许课程删空后继续保留该学期。
CREATE TABLE IF NOT EXISTS semester (
    term VARCHAR(20) NOT NULL COMMENT '学期编码，如 2025-2026-1（主键）',
    name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '展示名称，留空由应用按编码生成',
    start_date DATE DEFAULT NULL COMMENT '学期开始日期（仅展示）',
    end_date DATE DEFAULT NULL COMMENT '学期结束日期（仅展示）',
    is_current TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否当前学期：全表最多一行为 1，由应用在切换时重置',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (term),
    -- 启动时按 is_current 定位当前学期
    KEY idx_semester_current (is_current)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '学期字典表';
