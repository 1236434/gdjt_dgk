#!/usr/bin/env bash
# 服务器端安装 / 升级脚本（需要 root）
#
# 用法：把 course-system-release.tar.gz 传到服务器，解压后在该目录执行
#   sudo bash install.sh
#
# 幂等：可以反复执行（升级就再跑一次）。会保留既有的 /etc/course-system/app.env
# 与上一版 jar（用于回滚），不会覆盖你手改过的配置。
set -euo pipefail

APP_DIR=/opt/course-system
WEB_DIR=/var/www/course-system
ENV_DIR=/etc/course-system
ENV_FILE="$ENV_DIR/app.env"
UNIT_FILE=/etc/systemd/system/course-system.service
SERVICE=course-system
RUN_USER=coursys

if [ "$(id -u)" -ne 0 ]; then
    echo "请用 root 执行：sudo bash install.sh" >&2
    exit 1
fi

if [ ! -f app.jar ] || [ ! -d static ]; then
    echo "当前目录不像发布包（缺 app.jar 或 static/），请在解压后的目录里执行" >&2
    exit 1
fi

echo "==> 1/7 创建运行用户与目录"
if ! id "$RUN_USER" >/dev/null 2>&1; then
    # 系统用户、不分配登录 shell：这个账号只用来跑 jar，不需要能登录
    useradd --system --home-dir "$APP_DIR" --shell /usr/sbin/nologin "$RUN_USER"
fi
install -d -o "$RUN_USER" -g "$RUN_USER" "$APP_DIR" "$APP_DIR/logs"
install -d "$ENV_DIR"
install -d "$WEB_DIR"

echo "==> 2/7 备份上一版后端（便于回滚）"
if [ -f "$APP_DIR/app.jar" ]; then
    cp -p "$APP_DIR/app.jar" "$APP_DIR/app.jar.prev"
    echo "    已备份为 $APP_DIR/app.jar.prev"
fi

echo "==> 3/7 安装后端 jar"
install -o "$RUN_USER" -g "$RUN_USER" -m 640 app.jar "$APP_DIR/app.jar"

echo "==> 4/7 安装前端静态文件"
# 先清空旧文件：Vite 每次构建的文件名都带 hash，不清理会无限堆积
find "$WEB_DIR" -mindepth 1 -delete
cp -R static/. "$WEB_DIR"/
chown -R root:root "$WEB_DIR"
chmod -R a+r "$WEB_DIR"

echo "==> 5/7 处理环境变量文件"
if [ -f "$ENV_FILE" ]; then
    echo "    $ENV_FILE 已存在，保留不动（新增配置项请对照 app.env.example 手动补）"
else
    install -m 640 -o root -g "$RUN_USER" app.env.example "$ENV_FILE"
    echo "    已生成 $ENV_FILE"
    echo "    ⚠️  必须编辑它填好 DB_PASSWORD 与 JWT_SECRET，否则服务起不来："
    echo "       sudo vi $ENV_FILE"
    echo "       JWT_SECRET 用 openssl rand -base64 48 生成"
fi

echo "==> 6/7 安装 systemd 服务"
install -m 644 course-system.service "$UNIT_FILE"
systemctl daemon-reload
systemctl enable "$SERVICE" >/dev/null
systemctl restart "$SERVICE"

echo "==> 7/7 等待服务就绪"
# 后端启动要连库 + 播种学期字典，给到 60 秒；起不来就把最近日志打出来，不用再手敲 journalctl
for i in $(seq 1 30); do
    if curl -fsS -o /dev/null "http://127.0.0.1:8080/api/health" 2>/dev/null; then
        echo "    后端已就绪（/api/health 返回 200）"
        break
    fi
    if [ "$i" -eq 30 ]; then
        echo "    ✗ 60 秒内未就绪，最近 40 行日志：" >&2
        journalctl -u "$SERVICE" -n 40 --no-pager >&2 || true
        exit 1
    fi
    sleep 2
done

if command -v nginx >/dev/null 2>&1; then
    if [ -f /etc/nginx/conf.d/course-system.conf ]; then
        nginx -t && systemctl reload nginx && echo "    Nginx 配置已重新加载"
    else
        echo "    提示：还没有 /etc/nginx/conf.d/course-system.conf"
        echo "          请参考 nginx.conf.example 配置后执行 nginx -t && systemctl reload nginx"
    fi
else
    echo "    提示：未检测到 nginx，如需反代请自行配置"
fi

cat <<'EOF'

安装完成。常用命令：

  systemctl status course-system        查看状态
  journalctl -u course-system -f        跟踪日志
  systemctl restart course-system       重启（改完 app.env 后必须执行）
  tail -f /opt/course-system/logs/course-system.log

回滚到上一版：

  systemctl stop course-system
  mv /opt/course-system/app.jar.prev /opt/course-system/app.jar
  systemctl start course-system

首次部署别忘了：

  1. 建库并导入结构（新库用 database/schema.sql + seed.sql；
     老库按版本顺序执行 database/migration/ 下的脚本）
  2. 编辑 /etc/course-system/app.env，填 DB_PASSWORD / JWT_SECRET
  3. 配 HTTPS —— 学生登录发的是明文密码
EOF
