# 线上选课系统

<p>
  <a href="https://github.com/OWNER/course-system/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/OWNER/course-system/actions/workflows/ci.yml/badge.svg"></a>
  <img alt="License" src="https://img.shields.io/badge/License-MIT-blue.svg">
  <img alt="Java" src="https://img.shields.io/badge/Java-17-orange.svg">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F.svg">
  <img alt="Vue" src="https://img.shields.io/badge/Vue-3-42B883.svg">
  <img alt="MySQL" src="https://img.shields.io/badge/MySQL-8.0-4479A1.svg">
  <img alt="PRs Welcome" src="https://img.shields.io/badge/PRs-welcome-brightgreen.svg">
</p>

一个前后端分离的高校选课系统：学生自助注册后按学期选课 / 退课 / 查课表与成绩，教师查看自己的课程、名单并录入成绩，管理员维护课程、先修关系、成绩、账号与选课窗口，并有数据看板与批量导入导出。课程按学期开设，同一门课可在不同学期重复开班，选课、课表、学分与看板都按学期隔离；学期字典可在管理端维护并一键切换当前学期。每个请求都带链路编号（traceId），线上报错时凭编号即可定位整条日志。

![选课页](docs/screenshots/enrollment.png)

<details>
<summary>更多截图（课表 / 成绩 / 看板 / 学期管理 / 审计）</summary>

| 我的课表（网格 + 导出 ics） | 我的成绩（重修标记） |
| --- | --- |
| ![课表](docs/screenshots/timetable.png) | ![成绩](docs/screenshots/grades.png) |

| 数据看板（按学期统计） | 学期管理（一键切换当前学期） |
| --- | --- |
| ![看板](docs/screenshots/dashboard.png) | ![学期](docs/screenshots/semesters.png) |

| 成绩管理（批量导入 / 导出） | 操作审计（可按 traceId 追溯） |
| --- | --- |
| ![成绩管理](docs/screenshots/admin-grades.png) | ![审计](docs/screenshots/audit.png) |

</details>

## 目录

- [技术栈](#技术栈) · [目录结构](#目录结构) · [功能](#功能)
- [快速开始](#快速开始)（Docker / 本地开发 / 裸机部署）
- [配置项](#配置项) · [接口一览](#接口一览) · [关键设计](#关键设计)
- [测试](#测试) · [代码检查与 CI](#代码检查与-ci) · [已知限制](#已知限制)
- [贡献](#贡献) · [许可](#许可)

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Spring Boot 3.3.5、MyBatis-Plus 3.5.7、JWT（jjwt 0.11.5）、BCrypt、MySQL 8、springdoc-openapi 2.6、Apache POI 5.2.5 |
| 前端 | Vue 3、Vite 6、Pinia、Vue Router 4、Element Plus 2（按需引入 + 路由懒加载） |
| 构建 | Maven（JDK 17）、npm |
| 质量 | ESLint 9（flat config + eslint-plugin-vue）、GitHub Actions |
| 部署 | Docker Compose（MySQL + 后端 + Nginx 静态站）、裸机 systemd + Nginx |

## 目录结构

```
dgk/
├── backend/                 Spring Boot 服务，context-path 为 /api
│   ├── src/main/java/com/example/course/
│   │   ├── common/          统一响应 Result / PageResult、异常、状态码
│   │   ├── config/          CORS、MyBatis-Plus、密码编码器、Jackson、选课策略、登录安全策略
│   │   ├── controller/      Auth / Course / Enrollment / Timetable / Grade / Stats / Health
│   │   │                    AdminCourse / AdminGrade / AdminUser / AdminMeta / AuditLog
│   │   ├── dto/             请求体与对外视图
│   │   ├── entity/          数据库实体
│   │   ├── mapper/          MyBatis-Plus Mapper（联表、聚合查询用 @Select）
│   │   ├── security/        JWT 生成解析、登录拦截、登录失败锁定、选课限流
│   │   ├── service/         业务逻辑
│   │   └── support/         课程视图批量装配、教师姓名副本同步、学期规则与当前学期时钟、
│   │                       真实 IP、请求链路编号、文件下载响应
│   ├── src/test/java/       并发、分页、教务、先修、成绩、账号、看板、学期、审计、链路编号测试
│   └── src/test/resources/  application-test.yml（测试库配置）
├── frontend/                Vue 3 单页应用
│   ├── eslint.config.js     ESLint 9 扁平配置（只开正确性规则）
│   └── src/
│       ├── router/           路由与角色守卫（全部懒加载）
│       ├── stores/           Pinia 登录态
│       ├── test/             测试环境补齐（jsdom 缺的 ResizeObserver / matchMedia）
│       ├── utils/            请求封装（超时 / 上传 / 下载）、格式化、学期、密码策略
│       │   └── __tests__/    Vitest 用例
│       └── views/            登录 / 注册 / 选课 / 课表 / 成绩 / 看板 / 教务 / 成绩管理 /
│                             学期管理 / 用户管理 / 操作审计 / 个人中心 / 404
├── database/
│   ├── schema.sql           建表（不删表，可重复执行，生产可用）
│   ├── seed.sql             演示数据（INSERT IGNORE，可反复执行）
│   ├── reset-local.sql      本地清库（⚠️ 会 DROP 全部表）
│   └── migration/           已有库的增量升级脚本（v2 教师与先修、v3 成绩、v4 账号状态、v5 审计、v6 学期维度、v7 学期字典、v8 重修留痕）
├── deploy/                  裸机部署（build.sh 打包、install.sh 安装、systemd 单元、Nginx 配置、运行手册）
├── .github/workflows/ci.yml  CI：后端集成测试 + 前端 lint / 单测 / build
└── docker-compose.yml
```

## 功能

**学生**

- **自助注册**：填写学号 / 姓名 / 院系 / 密码即可开通学生账号（教师与管理员账号只能由教务创建）
- 按学期浏览课程：默认当前学期，可切换学期回看往期开设；支持按名称 / 编号 / 教师 / 院系检索
- 列表展示上课时间、先修课程与所属学期
- 先修课程标注「已修 / 未修」：按成绩表判定，先修课最高分达到及格线才算已修
- 选课校验：选课窗口、课程开放、不重复、有余量、不撞课、不超学分上限、先修课成绩达标
- 退课（超过退课截止时间后按钮置灰并给出提示）
- 我的课表（按星期 / 节次网格展示）、本学期已选总学分、**导出 .ics 日历**，均可按学期切换
- 我的成绩：跨学期查看成绩、是否及格、第几次修读（重修有标记）、及格门数与已修学分统计，可按学期筛选；
- **重修**：挂科后可跨学期重修同一门课，已及格是否允许刷分由配置决定；已修学分 / 加权平均按课程编号去重，重修不会重复累加
- **导出成绩单**：一键下载本人全部学期成绩（CSV，Excel 直接打开），明细带修读次数，末尾附课程数、已修学分、加权平均分与重修门数

**教师**

- 数据看板：自己授课课程的选课人次、容量利用率、成绩及格率与热门课程
- 查看自己授课的课程列表（按 `teacher_id` 精确归属，未绑定的老数据回退按姓名匹配）
- 查看每门课的选课名单，并导出 CSV
- **录入 / 修改 / 删除自己课程的成绩**，支持 CSV / Excel 批量导入与导出

**管理员**

- 数据看板：按学期统计课程、学生 / 教师数、选课人次、容量利用率、院系分布、热门课程、成绩及格率
- 课程分页管理，支持按学期 / 关键字 / 院系筛选；新增 / 编辑课程（**开课学期**、多条时间、绑定教师账号、维护先修关系 + 环路检测）
- 开启 / 关闭选课；删除课程（软删除，学生自动退课，历史记录保留）
- **学期管理**：维护学期字典（展示名、起止日期），一键切换当前学期 —— 切换后学生的选课范围、课表、
  学分与看板口径立即跟着变，不需要改配置重启服务
- 成绩管理：全部课程成绩的录入、修改、删除、**批量导入（CSV / Excel）/ 导出 / 模板下载**
- 用户管理：学生 / 教师 / 管理员账号分页筛选、新增、编辑、重置密码、启用 / 禁用
- 操作审计：成绩增删改与导入、账号增改 / 重置密码 / 启停、课程与学期增删改、切换当前学期都会留痕，
  可按操作类型、关键字、日期区间追溯；审计日志按保留期（默认 365 天）自动清理，也可手动触发
- 选课窗口、退课截止、学分上限、先修及格线、当前学期、注册开关、登录锁定等策略均可用环境变量配置

**账号与安全**

- 登录失败连续 5 次锁定 10 分钟（可配），锁定期间不校验密码
- 账号禁用后无法登录，已签发的 token 也立即失效（每个请求核对账号状态）
- 个人中心：修改姓名 / 院系、修改密码（需原密码，改后重新登录）
- 密码策略：新设置（新增账号 / 重置 / 修改）的密码需 **8~32 位且同时包含字母和数字**；历史弱口令仍可登录，只在下一次改密时要求升级
- 至少保留一个可用管理员，不能禁用 / 降级自己或最后一个管理员

## 快速开始

### 方式一：Docker Compose

```bash
docker compose up --build
```

启动后访问 <http://localhost:8080>。MySQL 首次启动会依次执行 `schema.sql`（建表）与 `seed.sql`（演示数据）。

### 方式二：本地开发

1. 初始化数据库（MySQL 8.0.16+）：

   ```bash
   cd database
   mysql -uroot -p < schema.sql     # 建库建表，可重复执行
   mysql -uroot -p < seed.sql       # 演示数据，生产环境跳过
   ```

   - **已有库升级**：执行 `database/migration/` 下按日期命名的脚本，脚本都是幂等的，可反复执行。
     按顺序执行 `2026-11-30-v2-teacher-and-prerequisite.sql`、`2026-11-30-v3-grade.sql`、
     `2026-11-30-v4-user-status.sql`、`2026-11-30-v5-audit-log.sql`、`2026-11-30-v6-term.sql`、
     `2026-11-30-v7-semester.sql`、`2026-11-30-v8-retake.sql` 即可从旧版本升级到当前结构。**v6 会把已有课程回填到脚本里写的学期**，
     执行前请把脚本中的 `2025-2026-1` 改成你的实际学期，并与 `CURRENT_TERM` 保持一致。
     **v7 会建学期字典并把课程里已出现的学期补登记进去**，执行后重启后端即可；
     之后换学期在「学期管理」页操作，`CURRENT_TERM` 只作为首次启动的兜底值。
     **v8 给 `enrollment` 加 `retake` 列并按历史成绩回填**，可重复执行；不执行的话选课会因缺列失败，所以这一步必须做。
   - 成绩表需要真实成绩数据，历史选课记录不会自动转成成绩（避免伪造成绩），请在「成绩管理」中录入或导入。
   - **本地清库重来**：先 `mysql -uroot -p < reset-local.sql`，再依次执行上面两条。

2. 启动后端：

   ```bash
   cd backend
   DB_PASSWORD=你的密码 JWT_SECRET=至少32字节的随机字符串 mvn spring-boot:run
   ```

   默认端口 8080，接口前缀 `/api`，默认激活 `dev` profile（会打印 SQL），健康检查为 `GET /api/health`。

   **接口文档（Swagger UI）**：<http://localhost:8080/api/swagger-ui.html>，原始 OpenAPI JSON 在
   <http://localhost:8080/api/v3/api-docs>（可直接导入 Postman / Apifox）。点右上角 **Authorize**
   填入登录返回的 token 即可调需要鉴权的接口，不用自己加 `Bearer ` 前缀。对外网暴露的部署可用
   `SWAGGER_ENABLED=false` 关掉。

3. 启动前端：

   ```bash
   cd frontend
   npm install
   npm run dev
   npm run lint      # 提交前建议跑一次
   ```

   访问 <http://localhost:5173>，Vite 已配置 `/api` 代理到 `localhost:8080`。

### 方式三：裸机部署（systemd + Nginx）

学校给一台 Linux 服务器、没有 Docker 时走这套：

```bash
bash deploy/build.sh                  # 开发机 / CI：打出 jar + 前端静态文件 + 数据库脚本
scp deploy/course-system-release.tar.gz user@server:/tmp/
# 服务器上解压后
sudo bash install.sh                  # 建用户、装 jar 与静态文件、装 systemd 单元并启动
```

`deploy/` 里给了 systemd 单元、Nginx 站点配置、环境变量模板和一份完整的运行手册
（[`deploy/README.md`](deploy/README.md)），包含首次部署、升级、回滚、备份与常见故障排查。

### 测试账号

| 账号 | 密码 | 角色 | 说明 |
| --- | --- | --- | --- |
| student1 | 123456 | 学生 | 已修数据结构（86 分）、高数不及格（55 分） |
| student2 | 123456 | 学生 | 已修数据结构（92 分） |
| student3 | 123456 | 学生 | 已修数据结构（73 分）、线性代数（88 分） |
| teacher1 | 123456 | 教师 | 数据结构 |
| teacher2 | 123456 | 教师 | 操作系统、计算机网络 |
| admin | 123456 | 管理员 | 全部权限 |

> 仅用于本地演示，上线前请删除或改密。这些账号的 `123456` 是历史数据，仍能登录；
> 但新建账号或重置 / 修改密码时需满足「8~32 位且含字母和数字」的复杂度要求。
>
> 演示数据包含两个学期：`2025-2026-1`（7 门课，当前学期）与 `2026-2027-1`（2 门课，
> 其中 CS101 是同一门课在新学期的再次开设），用来演示学期切换与历史查询。
> 学生也可以在登录页点「学生注册」自助开通账号，默认立即生效。

## 配置项

后端通过环境变量注入，均有合理默认值（`application.yml`）：

| 变量 | 说明 | 默认 |
| --- | --- | --- |
| `DB_URL` | JDBC 连接串 | `jdbc:mysql://localhost:3306/course_system?...` |
| `DB_USERNAME` | 数据库账号 | `root` |
| `DB_PASSWORD` | 数据库密码 | 无，必填 |
| `JWT_SECRET` | JWT 签名密钥，**至少 32 字节** | 无，必填 |
| `JWT_EXPIRATION` | token 有效期（毫秒） | `86400000`（1 天） |
| `CORS_ALLOWED_ORIGINS` | 允许的前端来源，逗号分隔 | `http://localhost:5173` |
| `CURRENT_TERM` | 当前学期，选课 / 课表 / 学分 / 看板默认口径 | `2025-2026-1` |
| `MAX_CREDITS` | 单学期可选学分上限 | `30` |
| `PASSING_SCORE` | 先修课成绩及格线（百分制） | `60` |
| `ALLOW_RETAKE_AFTER_PASS` | 已及格后是否允许再选同一门课（刷分）。`false` 只拦已及格，挂科重修始终允许 | `true` |
| `ENROLL_START` | 选课开放时间，如 `2026-09-01T08:00:00` | 空，不限制 |
| `ENROLL_END` | 选课截止时间 | 空，不限制 |
| `CANCEL_DEADLINE` | 退课截止时间 | 空，不限制 |
| `REGISTER_ENABLED` | 是否开放学生自助注册 | `true` |
| `REGISTER_REQUIRES_APPROVAL` | 注册后是否需管理员审核启用 | `false` |
| `REGISTER_DEFAULT_DEPARTMENT` | 注册未填院系时的默认值 | `未分配` |
| `LOGIN_MAX_FAILURES` | 登录连续失败锁定阈值 | `5` |
| `LOGIN_LOCK_MINUTES` | 登录锁定时长（分钟） | `10` |
| `RATE_LIMIT_ENABLED` | 是否开启选课限流 | `true` |
| `RATE_LIMIT_CAPACITY` | 令牌桶容量（每人可连发的请求数） | `10` |
| `RATE_LIMIT_REFILL_SECONDS` | 桶从空到满的秒数 | `10` |
| `SPRING_PROFILES_ACTIVE` | `dev` / `prod` | `dev` |
| `SWAGGER_ENABLED` | 是否开启 Swagger UI 与 OpenAPI JSON | `true` |
| `AUDIT_ENABLED` | 是否记录操作审计 | `true` |
| `AUDIT_RETENTION_DAYS` | 审计日志保留天数，`0` 表示永久保留 | `365` |
| `AUDIT_CLEANUP_CRON` | 审计清理的 cron（秒 分 时 日 月 周） | `0 30 3 * * *`（每天 3:30） |
| `AUDIT_CLEANUP_BATCH_SIZE` | 单批删除条数 | `1000` |

`prod` profile 关闭 SQL 打印，并把连接池扩到 30、连接等待上限设为 3 秒（见 `application-prod.yml`）。

## 接口一览

所有响应统一为 `{ code, message, data }`，`code` 与 HTTP 状态码一致；除登录与健康检查外均需 `Authorization: Bearer <token>`。

实时文档见 Swagger UI（`/api/swagger-ui.html`），下表为便于阅读的汇总，共 48 个接口。

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/auth/login` | 公开 | 登录，返回 JWT（连续失败会锁定） |
| POST | `/api/auth/register` | 公开 | 学生自助注册（可按角色开关 / 审核模式） |
| GET | `/api/auth/me` | 登录 | 当前用户（兼容旧前端） |
| GET | `/api/auth/profile` | 登录 | 个人资料 |
| PUT | `/api/auth/profile` | 登录 | 修改姓名 / 院系 |
| PUT | `/api/auth/password` | 登录 | 修改密码（校验原密码） |
| GET | `/api/health` | 公开 | 健康检查（含数据库连通性） |
| GET | `/api/courses` | 登录 | 课程分页列表（含上课时间、先修课程），`term` 默认当前学期 |
| GET | `/api/courses/terms` | 登录 | 学期下拉选项（只返回编码，当前学期排第一） |
| GET | `/api/semesters` | 登录 | 学期字典（含展示名、起止日期、是否当前学期） |
| POST | `/api/admin/semesters` | 管理员 | 新增学期 |
| PUT | `/api/admin/semesters/{term}` | 管理员 | 修改学期名称 / 起止日期（未登记的学期会顺带补登记） |
| PATCH | `/api/admin/semesters/{term}/current` | 管理员 | 切换当前学期（立即生效，无需重启） |
| DELETE | `/api/admin/semesters/{term}` | 管理员 | 删除学期（当前学期、仍有课程或成绩的学期不可删） |
| GET | `/api/enrollments/my` | 登录 | 我的已选课程，`term` 默认当前学期 |
| GET | `/api/enrollments/policy` | 登录 | 选课窗口、学分上限、先修线、退课截止、能否退课 |
| POST | `/api/enrollments` | 学生 | 选课（限流 + 窗口校验） |
| DELETE | `/api/enrollments?courseId=` | 学生 | 退课（受截止时间约束） |
| GET | `/api/timetable/my` | 登录 | 我的课表，`term` 默认当前学期 |
| GET | `/api/timetable/export` | 登录 | 导出 .ics 课表 |
| GET | `/api/credits/my` | 登录 | 该学期已选总学分，`term` 默认当前学期 |
| GET | `/api/grades/my` | 学生 | 我的成绩（含是否及格），`term` 为空表示全部学期 |
| GET | `/api/grades/my/summary` | 学生 | 成绩汇总（按课程编号去重：课程数 / 已修学分 / 加权平均分 / 重修门数） |
| GET | `/api/grades/my/export` | 学生 | 导出本人成绩单 CSV（全部学期 + 修读次数 + 去重后的学分与加权平均分） |
| GET | `/api/admin/stats/overview` | 管理员 / 教师 | 数据看板（教师按授课范围统计），`term` 默认当前学期 |
| GET | `/api/admin/courses` | 管理员 / 教师 | 课程管理列表（教师仅自己授课的课），`term` 为空表示全部学期 |
| POST | `/api/admin/courses` | 管理员 | 新增课程（`term` 缺省为当前学期） |
| PUT | `/api/admin/courses/{id}` | 管理员 | 编辑课程 |
| PATCH | `/api/admin/courses/{id}/status?status=` | 管理员 | 开启 / 关闭选课 |
| DELETE | `/api/admin/courses/{id}` | 管理员 | 删除课程（软删除） |
| GET | `/api/admin/courses/{id}/enrollments` | 管理员 / 教师 | 选课名单 |
| GET | `/api/admin/teachers` | 管理员 | 授课教师下拉选项 |
| GET | `/api/admin/grades` | 管理员 / 教师 | 成绩分页（教师仅自己课程） |
| POST | `/api/admin/grades` | 管理员 / 教师 | 录入成绩 |
| PUT | `/api/admin/grades/{id}` | 管理员 / 教师 | 修改成绩 |
| DELETE | `/api/admin/grades/{id}` | 管理员 / 教师 | 删除成绩 |
| GET | `/api/admin/grades/students` | 管理员 / 教师 | 按学号 / 姓名搜索学生 |
| GET | `/api/admin/grades/export` | 管理员 / 教师 | 按筛选条件导出 CSV |
| GET | `/api/admin/grades/template` | 管理员 / 教师 | 下载导入模板，`?format=xlsx` 返回 Excel 模板 |
| POST | `/api/admin/grades/import` | 管理员 / 教师 | 批量导入成绩，`.csv` / `.xlsx` / `.xls`（有则更新，无则新增） |
| GET | `/api/admin/users` | 管理员 | 用户分页（关键字 / 角色 / 状态） |
| POST | `/api/admin/users` | 管理员 | 新增账号 |
| PUT | `/api/admin/users/{id}` | 管理员 | 编辑姓名 / 角色 / 院系 |
| PATCH | `/api/admin/users/{id}/status?status=` | 管理员 | 启用 / 禁用 |
| PATCH | `/api/admin/users/{id}/password` | 管理员 | 重置密码 |
| GET | `/api/admin/audit-logs` | 管理员 | 操作审计分页（关键字 / 操作类型 / 日期区间） |
| GET | `/api/admin/audit-logs/actions` | 管理员 | 审计操作类型下拉选项 |
| POST | `/api/admin/audit-logs/cleanup` | 管理员 | 按保留期清理审计日志，`?days=` 缺省用配置值 |

## 关键设计

- **并发选课不超卖**：名额扣减用带条件的原子更新 `UPDATE course SET selected_count = selected_count + 1 WHERE id = ? AND status = 1 AND selected_count < capacity`，直接比较列值，不使用读到的旧快照。
- **时间冲突不会漏判**：选课前对该学生所在 `user` 行加 `SELECT ... FOR UPDATE`，把同一学生的选课串行化，并以 `READ_COMMITTED` 保证拿到锁之后能读到前一个事务刚提交的记录；冲突判定由一条自连接 SQL 完成。
- **重复选课兜底**：`enrollment.active_key` 唯一索引在数据库层兜底，退课时置 `NULL`（MySQL 允许多个 NULL）。
- **先修课程按成绩判定**：`course_prerequisite` 存关系，`course_grade` 存成绩；选课时一条 `LEFT JOIN + MAX(score)` 查出所有未达标先修课（区分「未修」与「最高 xx 分」）并一次性提示，及格线由 `course.selection.passing-score` 配置；重修多学期取最高分。教务端改先修关系时在内存里做 DFS 环路检测。
- **成绩归属**：教师只能操作 `course.teacher_id = 自己` 的成绩；未绑定账号的老课程只有管理员能录，避免按姓名猜错人。
- **教师姓名副本**：课程列表与看板直接读 `course.teacher`（不 JOIN 用户表，省一次关联）。管理员在用户管理里改名、或教师自己在个人中心改名，都会通过 `TeacherNameSynchronizer` 回写这个副本；`seed.sql` 末尾也有一条按 `teacher_id` 对齐的纠正语句，避免历史数据对不上。
- **学期维度**：`course.term` 是课程的开课学期，唯一键从 `(course_code, deleted)` 改为 `(course_code, term, deleted)` —— 同一门课可以在不同学期各开一班，容量、教师、上课时间互不影响。选课 / 课表 / 学分 / 看板默认按 `course.selection.current-term` 过滤，教务端传 `term` 可以翻历史；空学期视为当前学期，保证老库升级前的数据不会突然「消失」。**先修课判定改按课程编号匹配历史成绩**（`course_grade` 里同一编号任意学期的最高分），先修课在新学期重开后，学生往年的成绩依然有效。
- **学期字典**：`semester` 表只管「学期清单 + 当前学期标记」，学期编码仍然是课程与成绩上的取值，不引入新外键。列表会把「课程里出现过、字典还没登记」的学期一并返回（点编辑时顺手补登记），所以老库升级后不会出现「课程有、下拉里没有」。当前学期由 `TermClock` 在进程内缓存（每个请求都会读它，不能每次查库），切换时写库 + 刷新缓存；`course.selection.current-term` 退化为首次启动时的兜底值。
- **重修**：同一门课在不同学期是不同的 `course` 记录（不同 id），原来的 `active_key = studentId-courseId` 天然允许跨学期重选，所以重修不需要新表，缺的只是「这次是重修」这个事实 —— 选课时按 `course_code` 查历史成绩，命中就在 `enrollment.retake` 留痕（留痕而非实时算：事后改成绩不应改变「当时为什么允许他选」）。已及格后是否还能选由 `allow-retake-after-pass` 决定，关掉只拦已及格、不影响挂科重修（否则学生毕不了业）。**统计口径必须按课程编号去重**：已修学分 / 加权平均取每门课最高分只算一次，否则重修一次学分翻倍 —— 这套口径集中在 `GradeStats`，选课页、成绩单、汇总接口共用，避免三处各算一套。
- **成绩归属学期**：录入 / 导入时不传学期就跟随课程学期；导入按「编号 + 学期」定位课程，找不到时提示这门课实际开设在哪个学期。
- **请求链路编号**：`TraceIdFilter` 以最高优先级给每个请求分配 16 位 traceId（合法的 `X-Request-Id` 会沿用，带空格 / 换行等非法入站值一律重新生成，避免往日志里插内容），写入 MDC 与响应头；错误响应体额外带 `traceId`，前端在 5xx 提示里显示「错误编号」。
- **审计保留期**：按 `audit.retention-days` 每天凌晨分批删除（每批 `cleanup-batch-size` 条、最多 100 批，避免一条 DELETE 长时间锁表），`0` 表示永久保留；定时清理没删到数据时不留痕，手动触发则一定留痕。
- **学生自助注册**：`POST /auth/register`，角色写死 `student`（这个接口一旦能造教师 / 管理员，权限体系就形同虚设），密码走同一套复杂度校验，同一 IP 每小时最多 5 次（内存计数）。`REGISTER_REQUIRES_APPROVAL=true` 时新账号 `status=0`，需管理员在用户管理里启用后才能登录。
- **成绩导入**：CSV 与 Excel 共用同一套逐行校验，按「学生 + 课程 + 学期」upsert；失败行返回文件里的物理行号与原因，不因单行失败回滚整批。格式按「扩展名 + 文件头」双重判断（xlsx 是 ZIP、xls 是 OLE2），所以把 xlsx 改名成 .csv 也能正确解析；CSV 自动识别 UTF-8 / GBK 与 BOM。Excel 只读第一个工作表、取前 4 列，数字单元格按原值输出（学号不会变成 `2.02E7` 或 `2021001.0`）。
- **操作审计**：`audit_log` 不建外键、不做逻辑删除，操作人姓名写入时快照，账号改名或删除都不影响追溯。操作人通过 `AuditContext`（ThreadLocal，由拦截器放入并在 `afterCompletion` 清理）传递，避免给每个 Service 方法加 `operatorId` 参数。审计写入用 `REQUIRES_NEW` 独立事务且失败只记日志——记不上日志不能反过来让业务操作失败。`audit.enabled=false` 可整体关闭（测试环境默认关闭，避免残留假数据）。
- **账号状态即时生效**：`AuthInterceptor` 每个请求按主键核一次账号状态，禁用账号后已签发 token 立即失效；角色也以数据库为准。
- **登录锁定**：按账号维度在内存里计数（5 次 / 10 分钟），锁定期间不校验密码；管理员重置密码会同步解锁。按账号而非 IP，避免校内同一出口误伤整间机房。
- **软删除**：`course.deleted` 用 `@TableLogic(delval = "id")`，删除时写入本行 id，配合唯一键 `(course_code, term, deleted)` 保证「同一学期内课程编号唯一、删除后可复用」。删除课程会取消其全部有效选课并把选课记录保留为历史。
- **分页**：统一返回 `{ records, total, pageNum, pageSize, pages }`，`pageSize` 上限 100，排序固定为主键以保证翻页稳定。
- **避免 N+1**：课程列表的时间安排与先修课程都一次性查出后按 courseId 分组装配；看板的九项汇总用一条 SQL 的子查询一次取回。
- **限流**：`/enrollments` 上按学生维度做内存令牌桶，超限直接 429，在进事务前就挡掉。
- **课表导出**：生成 iCalendar（.ics），按节次映射到常见作息时间，以导出周为起点按剩余周数生成 `RRULE`，可直接导入系统日历。

## 测试

测试是集成测试，需要一个可写的 MySQL。默认连接 `localhost:3306/course_system`、账号 `root`，可用环境变量覆盖：

| 变量 | 默认 |
| --- | --- |
| `TEST_DB_URL` | `jdbc:mysql://localhost:3306/course_system?...` |
| `TEST_DB_USERNAME` | `root` |
| `TEST_DB_PASSWORD` | `root` |
| `TEST_JWT_SECRET` | 内置测试密钥 |

```bash
cd backend
mvn test
# 或指定测试库
TEST_DB_PASSWORD=你的密码 mvn test
```

覆盖场景（21 个测试类、75 个用例）：

- `EnrollmentConcurrencyTest` — 并发选课只成功一次；两门时间冲突课程并发提交只成功一门
- `CoursePaginationTest` — 分页总数 / 页数 / offset 正确、`pageSize` 上限生效
- `AdminCourseServiceTest` — 新增课程与时间安排落库、课程编号唯一、教师数据可见范围
- `EnrollmentRuleTest` — 超过学分上限被拒绝且不产生脏数据
- `EnrollmentPrerequisiteTest` — 只有选课记录没有成绩被拒、成绩不及格被拒、及格（含正好 60 分）可正常选、重修取最高分、先修关系环路与自引用被拒
- `CourseLifecycleTest` — 软删除保留历史、课程编号可复用、授课教师按账号归属
- `GradeServiceTest` — 同一学期重复录入被拒、换学期可重修、只能给学生录成绩、改分刷新及格状态、删除成绩
- `GradeImportTest` — CSV 新增 / 更新 / 错误行号、Excel 导入（数值型学号按原值还原）、Excel 模板可读、教师只能操作自己课程成绩、导出含表头
- `AuthSecurityTest` — 连续失败锁定、禁用账号不能登录、改密码需原密码、改资料持久化
- `UserAdminServiceTest` — 重复账号 409、重置密码可登录、不能禁用自己或最后一个管理员、有业务数据不能改角色、教师改名同步到课程姓名副本、弱口令被拒
- `SelectionWindowTest` — 选课窗口关闭时拒绝选课且 policy 同步
- `StatsServiceTest` — 管理员全局统计、教师按课程隔离、学生无权访问
- `AuditLogTest` — 审计写入内容与操作人快照、无上下文时回退 system、按类型/关键字/日期筛选
- `TermScopeTest` — 课程按学期隔离、同一编号跨学期可重复开设、选课拒绝非本学期课程、学分与课表随学期变化、先修课按编号匹配历史成绩
- `RegisterTest` / `RegisterApprovalTest` / `RegisterDisabledTest` — 注册即可登录、角色锁定学生、重复学号 409、弱口令 400、同 IP 限流 429、审核模式下未启用不能登录、开关关闭时 403
- `SemesterServiceTest` — 新增学期与自动展示名、重复 409、格式与日期区间校验、切换当前学期后全局生效且只有一个当前学期、当前学期不可删、有课程的学期不可删、只在课程里出现的学期可补登记
- `AuditCleanupTest` — 超出保留期的审计被删除且保留期内不受影响、保留期为 0 时一条都不删
- `TraceIdFilterTest` — 缺省时生成 16 位编号、合法入站编号沿用、非法入站编号（含换行）重新生成、请求期间 MDC 可读且结束后被清理

### 前端

```bash
cd frontend
npm run test        # 跑一次（CI 用这个）
npm run test:watch  # 开发时监听
```

用 Vitest + jsdom，复用 `vite.config.js` 的插件与 `@` 别名，所以模板里的 `el-*` 组件在测试里同样按需解析 —— 不用为测试单独维护一套组件注册。覆盖（4 个文件、22 个用例）：

- `format.spec.js` — 时间安排格式化、空值与越界星期不产生 `undefined`
- `password.spec.js` — 密码规则接受 / 拒绝的边界，与后端 `PasswordPolicy` 对齐
- `term.spec.js` — 学期文案格式化、字典优先、缺失时按编码兜底、进程内缓存与强制刷新、接口全挂时降级不崩
- `MyGrades.spec.js` — 统计数字取自后端汇总（防止前端自己累加把重修学分算两遍）、重修显示次数、无重修时不显示噪音、导出走正确接口
- `RetakeTest` — 挂科后可跨学期重修并标记、同学期重复选仍 409、已及格刷分受开关控制（关闭时提示带分数、不落选课记录）、关闭开关不影响挂科重修、学分按课程编号去重、成绩明细与成绩单标注修读次数、按学期筛选后修读次数不回退

## 代码检查与 CI

**前端 lint**（ESLint 9 扁平配置 + `eslint-plugin-vue`）：

```bash
cd frontend
npm run lint        # 只报正确性问题
npm run lint:fix    # 自动修可修的部分
```

只启用「未定义变量 / 未使用变量 / Vue 模板常见错误」这类规则，不引入缩进、引号等格式化规则 —— 仓库风格已经统一，让 lint 去做格式仲裁只会产生大量无意义 diff。

**持续集成**（`.github/workflows/ci.yml`）在两个 job 里并行跑：

| job | 内容 |
| --- | --- |
| `backend` | 起 MySQL 8 service → 执行 `schema.sql` + `seed.sql` → `mvn -B test`，surefire 报告作为 artifact 上传 |
| `frontend` | `npm ci` → `npm run lint` → `npm run test` → `npm run build` |

同一分支的新提交会取消上一次未完成的运行。CI 里用 `npm ci` 严格按 `package-lock.json` 还原，避免「本地能过、CI 不过」。

## 已知限制

- **测试仍需真实 MySQL**：本机没有 Docker 时无法用 Testcontainers，因此测试直接连库并通过 `application-test.yml` 注入连接信息；有 Docker 的 CI 可以换成 Testcontainers 以彻底隔离。
- **限流与登录锁定是单实例内存实现**：多实例部署时实际阈值会按实例数放大，需要换成 Redis 计数。选课令牌桶、注册限流、登录失败计数都是这个前提。
- **审计清理是「删掉」而不是「归档」**：到期直接删除，不落冷存储。需要长期留存（等保 / 审计要求）的部署请把 `AUDIT_RETENTION_DAYS` 设为 `0`，由数据库备份承担留存职责。清理任务在多实例下会重复执行，但条件是「早于阈值」，重复执行没有副作用。
- **课程检索仍用 `LIKE '%kw%'`**：可匹配任意位置但用不到索引。课程表规模在万级以内时影响可忽略，真正需要时再引入 `FULLTEXT ... WITH PARSER ngram`（注意 ngram 默认 token 长度为 2，单字搜索会失效，届时搜索语义要一起调整）。
- **成绩导入的 Excel 限制**：只读第一个工作表、只取前 4 列、不解析合并单元格与批注；单次仍受 1000 行 / 2MB 限制。学号超过 15 位时 Excel 自身就会用双精度存数字而丢精度，这类学号请把单元格设为文本再填。
- **学期切换没有二次校验窗口**：管理员切换当前学期会立即对所有学生生效，误操作只能切回去。如果有「换届期」需求，可以给学期字典加一个预约生效时间字段。
- **重修次数不设上限，也不区分「补考」与「重修班」**：系统只记录第几次修读，统计取最高分。需要「最多重修 2 次」或「补考按 60 分记」这类校规时，要在选课校验和成绩录入两处各加一条规则；现在的模型没有字段承载「补考」这个身份。

## 贡献

欢迎提 issue 与 PR。动手前请先读 [CONTRIBUTING.md](CONTRIBUTING.md)：环境要求、提交前必跑的命令、数据库改动必须「`schema.sql` + 幂等迁移脚本」成对出现，以及提交信息格式。

- 报 Bug 请带上**请求的 traceId**（错误响应体里的 `traceId` 或响应头 `X-Request-Id`），后端日志按它一行就能捞全。
- 安全问题不要开公开 issue，见 [SECURITY.md](SECURITY.md)，里面有部署方的安全清单。
- 版本变更记录见 [CHANGELOG.md](CHANGELOG.md)。

## 许可

[MIT](LICENSE)。用于课程设计、毕业设计、校内试运行都可以，不需要额外授权；二次分发请保留版权声明。

