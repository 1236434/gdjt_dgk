# 裸机部署（systemd + Nginx）

适用场景：一台学校/院系的 Linux 服务器（Ubuntu 22.04 / Debian 12 / Rocky 9 均可），
没有 Kubernetes 也没有 Docker，只跑一个 Java 进程和 Nginx。

> 已经有 Docker 环境的话直接用根目录的 `docker-compose.yml`，不必走这套流程。

## 目录约定

| 路径 | 用途 |
| --- | --- |
| `/opt/course-system/app.jar` | 后端可执行 jar |
| `/opt/course-system/app.jar.prev` | 上一版 jar（回滚用） |
| `/opt/course-system/logs/` | 应用日志（`course-system.log`） |
| `/etc/course-system/app.env` | 全部密钥与策略配置，权限 `640 root:coursys` |
| `/etc/systemd/system/course-system.service` | systemd 单元 |
| `/var/www/course-system/` | 前端静态文件（Vite 构建产物） |
| `/etc/nginx/conf.d/course-system.conf` | Nginx 站点配置 |

运行用户是 `coursys`（系统用户、无登录 shell），只对 `/opt/course-system` 有写权限。

## 一、准备服务器

```bash
# JDK 17（Spring Boot 3 要求 17+）
sudo apt install -y openjdk-17-jre-headless nginx mysql-server
# Rocky / CentOS 用：sudo dnf install -y java-17-openjdk-headless nginx mysql-server

java -version   # 确认 17 以上
```

## 二、建库

**新库**（首次部署）：

```bash
sudo mysql -uroot -p
CREATE DATABASE course_system DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'coursys'@'localhost' IDENTIFIED BY '换成强密码';
GRANT ALL PRIVILEGES ON course_system.* TO 'coursys'@'localhost';
FLUSH PRIVILEGES;
```

```bash
mysql -ucoursys -p course_system < database/schema.sql
# 演示数据按需导入；正式库不要 seed（里面是 123456 的演示账号）
mysql -ucoursys -p course_system < database/seed.sql
```

**老库升级**：按版本顺序执行 `database/migration/` 下的脚本，**不要跳版本**：

```bash
for f in database/migration/*.sql; do
    echo "==> $f"
    mysql -ucoursys -p course_system < "$f" || break
done
```

两个必须注意的点：

1. `v6-term.sql` 里把老课程回填到 `'2025-2026-1'`，**执行前改成你实际的学期**，并与 `CURRENT_TERM` 一致。
2. `v8-retake.sql` 给 `enrollment` 加 `retake` 列。**不执行的话选课会直接报错**（Mapper 会带上这一列）。

## 三、构建发布包（在开发机 / CI 上）

```bash
bash deploy/build.sh
# 产物：deploy/course-system-release.tar.gz
```

仓库里不带构建产物，所以这一步必须在有 Maven + Node 的机器上做一次。

## 四、安装

```bash
scp deploy/course-system-release.tar.gz user@server:/tmp/
ssh user@server
sudo mkdir -p /tmp/release && sudo tar -xzf /tmp/course-system-release.tar.gz -C /tmp/release
cd /tmp/release && sudo bash install.sh
```

首次执行时 `install.sh` 会生成 `/etc/course-system/app.env` 并**停下等你填密码**：

```bash
sudo vi /etc/course-system/app.env
#   必填：DB_PASSWORD、JWT_SECRET（openssl rand -base64 48）
sudo systemctl restart course-system
systemctl status course-system
```

## 五、配置 Nginx

```bash
sudo cp /tmp/release/nginx.conf.example /etc/nginx/conf.d/course-system.conf
sudo vi /etc/nginx/conf.d/course-system.conf   # 改 server_name 与证书路径
sudo nginx -t && sudo systemctl reload nginx
```

三个容易踩的地方：

- **必须配 HTTPS**。登录接口收的是明文密码，纯 HTTP 等于把全校账号挂在网上。
- **`location /api/` 不要加尾斜杠**。后端 `context-path` 是 `/api`，加了斜杠会变成 `/api/api/...`。
- **`X-Forwarded-For` 用 `$remote_addr`**，不要用 `$proxy_add_x_forwarded_for`。后端按这个头取真实 IP 做注册限流和审计；保留客户端自带的值等于允许外部伪造 IP 绕过限流。

## 六、验证

```bash
curl -s http://127.0.0.1:8080/api/health            # {"code":200,...}
curl -sI https://course.example.edu.cn/ | head -3   # 200，且 Content-Type 是 text/html
curl -s https://course.example.edu.cn/api/health    # 走 Nginx 也应是 200
```

浏览器打开站点，用演示账号（`admin / 123456`，**上线前必须改**）登录，
在「学期管理」里把当前学期设成本学期，然后在「用户管理」里停用或改掉演示账号密码。

## 七、日常运维

```bash
systemctl restart course-system      # 改完 app.env 必须重启
journalctl -u course-system -f       # 跟踪日志（每行带 traceId）
tail -f /opt/course-system/logs/course-system.log

# 备份（结构 + 数据，恢复用 mysql < backup.sql）
mysqldump -ucoursys -p --single-transaction --routines course_system | gzip > backup-$(date +%F).sql.gz
```

**升级**：重新 `build.sh` → 传包 → 解压 → `sudo bash install.sh`。脚本会先把旧 jar 备份成 `app.jar.prev`。

**回滚**：

```bash
sudo systemctl stop course-system
sudo mv /opt/course-system/app.jar.prev /opt/course-system/app.jar
sudo systemctl start course-system
```

注意：回滚代码不回滚数据库。如果新版本执行过迁移脚本（加了列/表），旧版本一般仍能跑（加列不破坏读），
但**不要回滚到会删列或改语义的版本**。升级前先备份，这是唯一可靠的回滚方案。

## 八、常见问题

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 启动报 `Access denied for user` | `app.env` 里密码没填或填错 | 改 `DB_PASSWORD` 后 `systemctl restart` |
| 启动报 `Unknown column 'retake'` | 没执行 v8 迁移 | 执行 `database/migration/2026-11-30-v8-retake.sql` |
| 启动报 `JWT_SECRET` 相关的 `WeakKeyException` | 密钥短于 32 字节 | 用 `openssl rand -base64 48` 重新生成 |
| 页面 502 | 后端没起来 | `journalctl -u course-system -n 50` 看真实原因 |
| 刷新子页面 404 | Nginx 少了 `try_files ... /index.html` | 参考 `nginx.conf.example` 的 `location /` |
| 选课时间差 8 小时 | 服务器或 JVM 时区不是东八区 | `timedatectl set-timezone Asia/Shanghai`，并在 `app.env` 里写 `TZ=Asia/Shanghai` |
| 上传 Excel 报 413 | Nginx `client_max_body_size` 太小 | 调到 8m（后端限制 5MB） |

## 九、单机部署的已知边界

- **限流与登录锁定是进程内内存实现**：多实例部署时阈值会按实例数放大。单机部署没有这个问题，但如果将来上多台，需要换 Redis 计数。
- **审计清理是删除不是归档**：等保/审计要求长期留存时把 `AUDIT_RETENTION_DAYS` 设为 `0`，由数据库备份承担留存。
- **选课高峰**：单机 30 个数据库连接（`application-prod.yml`）大致能扛住几百人同时抢课；上千人规模建议先压测，再考虑加实例 + Redis。
