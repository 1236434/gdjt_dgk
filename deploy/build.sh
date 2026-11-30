#!/usr/bin/env bash
# 构建可发布的产物包（在开发机 / CI 上跑，不需要 root）
#
#   bash deploy/build.sh
#
# 产物：deploy/release/ 目录 + deploy/course-system-release.tar.gz
# 里面是「一个 jar + 一份前端静态文件 + 数据库脚本 + 部署文件」，
# 拷到服务器解压后执行 install.sh 即可，服务器上不需要装 JDK 以外的构建工具。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/deploy/release"
MVN="${MVN:-mvn}"

echo "==> 清理旧产物"
rm -rf "$OUT" "$ROOT/deploy/course-system-release.tar.gz"
mkdir -p "$OUT"

echo "==> 构建后端（跳过测试，测试请在 CI 或本地单独跑）"
cd "$ROOT/backend"
"$MVN" -B -DskipTests clean package
# 只认可执行 jar，不要 .original（那是未重新打包的瘦 jar）。
# 用 find -print -quit 而不是 ls | grep | head：head 提前关管道会让 grep 收到
# SIGPIPE，配合 set -o pipefail 会误判为构建失败。
JAR=$(find target -maxdepth 1 -name 'course-system-*.jar' ! -name '*.original' -print -quit)
if [ -z "$JAR" ]; then
    echo "没有找到可执行 jar，请确认 mvn package 是否成功" >&2
    exit 1
fi
cp "$JAR" "$OUT/app.jar"

echo "==> 构建前端"
cd "$ROOT/frontend"
# CI 上用 ci：严格按 lock 还原，避免「本地能过 CI 不过」。
# 本地开发机上用 install：npm ci 会先整体清空 node_modules，在 Windows 上容易被
# 文件占用/杀软打断，留下半残目录；install 只做增量，踩坑概率低得多。
if [ "${CI:-}" = "true" ]; then
    npm ci
else
    npm install --no-audit --no-fund
fi
npm run build
cp -R dist "$OUT/static"

echo "==> 收集数据库脚本"
mkdir -p "$OUT/database"
cp "$ROOT/database/schema.sql" "$ROOT/database/seed.sql" "$OUT/database/"
cp -R "$ROOT/database/migration" "$OUT/database/"

echo "==> 收集部署文件"
cp "$ROOT/deploy/course-system.service" \
   "$ROOT/deploy/app.env.example" \
   "$ROOT/deploy/nginx.conf.example" \
   "$ROOT/deploy/install.sh" \
   "$OUT/"

echo "==> 记录版本信息（出问题时能确认线上跑的是哪次构建）"
{
    echo "built_at: $(date '+%Y-%m-%d %H:%M:%S %z')"
    echo "git_commit: $(git -C "$ROOT" rev-parse --short HEAD 2>/dev/null || echo unknown)"
    echo "backend_jar: $(basename "$JAR")"
} > "$OUT/BUILD_INFO.txt"

tar -czf "$ROOT/deploy/course-system-release.tar.gz" -C "$OUT" .
echo
echo "完成：deploy/course-system-release.tar.gz"
du -h "$ROOT/deploy/course-system-release.tar.gz" | awk '{print "体积：" $1}'
echo "下一步：把压缩包传到服务器，解压后 sudo bash install.sh"
