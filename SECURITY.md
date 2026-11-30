# 安全策略

## 支持范围

| 版本 | 是否接收安全修复 |
| --- | --- |
| 1.x | 是 |

## 报告漏洞

**请不要开公开 issue。** 通过 GitHub 仓库的
[Security Advisories](../../security/advisories/new) 私下报告，或在仓库主页
「Security → Report a vulnerability」提交。请附上：

- 受影响的接口与版本
- 复现步骤（含必要的请求体与账号角色）
- 实际影响（越权读写？信息泄露？拒绝服务？）
- 你希望的披露方式与时间

一般会在 3 个工作日内首次回复。修复发布后再公开细节，报告者会在 CHANGELOG 中署名（除非你要求匿名）。

## 部署方的安全清单

这个项目默认按「校内网、可信用户」设计，公网部署前请逐项确认：

- [ ] **改掉演示账号**：`database/seed.sql` 里的 `admin` / `teacher1` / `student1` 密码都是 `123456`。生产环境不要导入 seed，或导入后立即改密 / 禁用。
- [ ] **换 JWT 密钥**：`JWT_SECRET` 至少 32 字节随机值（`openssl rand -base64 48`）。密钥泄露等于所有账号被冒充，且改密钥会让所有已登录用户下线（这正是它该有的行为）。
- [ ] **关掉 Swagger**：对外网开放时设 `SWAGGER_ENABLED=false`，避免把全部接口与参数结构暴露给扫描器。
- [ ] **收紧 CORS**：`CORS_ALLOWED_ORIGINS` 只填真实前端域名，不要用 `*`。
- [ ] **数据库最小权限**：应用账号只给自己的库授权，不要用 root。
- [ ] **Nginx 传递真实 IP**：反向代理必须设 `X-Forwarded-For $remote_addr`（`deploy/nginx.conf.example` 已按此配置）。若直接透传客户端传来的 `X-Forwarded-For`，注册限流与日志里的 IP 都能被伪造。
- [ ] **全站 HTTPS**：JWT 走明文 HTTP 等于把 token 广播出去。
- [ ] **限制注册**：不需要自助注册时设 `REGISTER_ENABLED=false`；需要但要审核时设 `REGISTER_REQUIRES_APPROVAL=true`。

## 已有的防护与边界

已经做的：

- 密码 BCrypt 加盐哈希，接口与日志都不回显密码；改密需校验原密码
- 角色与权限以数据库为准，每个请求核一次账号状态；越权判断在 Service 层，教师只能操作自己课程的成绩
- 登录失败锁定、选课令牌桶限流、注册同 IP 限流
- 审计日志记录关键写操作，操作人姓名快照，账号改名 / 删除不影响追溯
- 下载文件名用 `Content-Disposition.attachment().filename(name, UTF_8)`，避免文件名注入
- 入站 `X-Request-Id` 若含空格 / 换行等非法字符一律重新生成，避免日志注入
- SQL 全部走 MyBatis 参数绑定，没有字符串拼接

明确**没有**做的（需要按场景自行加固）：

- 没有 CSRF token：接口用 `Authorization` 头而非 Cookie 承载凭证，天然不受 CSRF 影响；若改成 Cookie 方案必须同时补 CSRF 防护
- 没有多因素认证、没有密码历史与定期强制改密
- 限流与锁定是单实例内存实现，多实例部署时实际阈值按实例数放大
- 没有对上传文件做病毒扫描：成绩导入只解析 CSV / Excel 前 4 列，限制 1000 行 / 2MB，但解析库（POI）本身的漏洞需随版本升级跟进
