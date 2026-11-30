# 参与贡献

感谢你愿意改进这个项目。下面是最短的路径：先把项目跑起来，改完代码确保测试全绿，再开 PR。

## 环境要求

| 依赖 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 17+ | 后端编译目标是 17，更高版本（21 / 27）也能跑 |
| Maven | 3.6+ | 或直接用 IDE 内置的 |
| Node.js | 20+ | 前端构建与单测 |
| MySQL | 8.0.16+ | 用到 `CHECK` 与窗口函数 |

## 本地开发

```bash
# 1. 数据库
cd database
mysql -uroot -p < schema.sql     # 建库建表，可重复执行
mysql -uroot -p < seed.sql       # 演示数据，只有本地开发需要

# 2. 后端（默认 8080，接口前缀 /api）
cd backend
DB_PASSWORD=你的密码 JWT_SECRET=至少32字节的随机字符串 mvn spring-boot:run

# 3. 前端（默认 5173，已代理 /api 到 8080）
cd frontend
npm install
npm run dev
```

已经有库要升级时，按顺序执行 `database/migration/` 下的脚本（都是幂等的，可反复跑）。

## 提交前必须做

```bash
cd backend  && mvn test                      # 21 个测试类 / 75 个用例
cd frontend && npm run lint && npm run test  # 0 problem / 22 个用例
cd frontend && npm run build                 # 确认能出包
```

测试连的是真实 MySQL（`TEST_DB_*` 可覆盖），不是 H2 —— 分页、唯一索引冲突、`FOR UPDATE` 这些行为必须由真实数据库验证，换成内存库会失去意义。

CI 会在 PR 上跑同样的命令，本地过了基本就稳。

## 代码约定

- **数据库改动必须成对出现**：更新 `database/schema.sql`（新库直接建对），同时在 `database/migration/` 加一个按日期命名的新脚本（老库能升上来）。脚本必须幂等 —— 重复执行不能报错，也不能重复插数据。用 `information_schema` 判断列是否存在，而不是假设用户在空库上跑。
- **迁移脚本不许写死环境相关的值**：学期、账号、密码一律用占位或从现有数据推导，并在 README 里说明需要替换什么。
- **接口变更要同步 README 的接口表**，新增接口顺手加 Swagger 注解（项目用 springdoc，注解即文档）。
- **权限校验写在 Service 层**：Controller 只做参数收集，越权判断（教师只能改自己课程的成绩等）必须在 Service 里，避免将来加一个入口就漏一次。
- **不引入格式化工具**：ESLint 只开正确性规则（未定义变量、未使用变量、Vue 模板错误），缩进引号靠人工保持一致。让 lint 去做格式仲裁只会产生大量无意义 diff。
- **中文注释，术语统一**：注释解释「为什么这么做」而不是「这行在干什么」。类名、方法名、变量名用英文。

## 提交信息

采用 Conventional Commits，标题一行说清改了什么，正文写动机与影响面：

```
feat(enrollment): 支持跨学期重修并留痕

同一门课在不同学期是不同 course 记录，active_key 天然允许重选，
缺的是「这次是重修」这个事实，所以在选课时按课程编号查历史成绩
并在 enrollment.retake 留痕。

统计口径改为按课程编号去重，否则重修一次学分翻倍。
```

常用类型：`feat` / `fix` / `refactor` / `perf` / `test` / `docs` / `chore`。一次提交只做一件事，不要把无关的格式化混进来。

## 分支与 PR

1. 从 `main` 切分支：`feat/xxx`、`fix/xxx`、`docs/xxx`。
2. 一个 PR 只解决一个问题，标题与提交信息风格一致。
3. PR 描述里写清三件事：**为什么要改**、**改了什么**、**怎么验证的**（跑了哪些测试，手工点了哪些页面）。
4. 新增业务逻辑要带测试；纯文档 / 样式改动可以不补，但要在描述里说明。
5. CI 必须全绿。如果 CI 挂了但你认为与本 PR 无关，先在描述里说明，不要直接跳过。

## 报告问题

- 功能异常请用 Bug 模板，附上**请求的 traceId**（错误响应体里的 `traceId` 字段，或响应头 `X-Request-Id`）——后端日志按它一行就能捞全。
- 安全问题不要开公开 issue，见 [SECURITY.md](SECURITY.md)。

## 许可

提交的代码默认以 [MIT](LICENSE) 协议发布。
