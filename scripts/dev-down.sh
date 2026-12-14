#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN="$ROOT/.run"
for f in backend admin platform dealer customer mtt-test-tool; do
  if [ -f "$RUN/$f.pid" ]; then
    pid="$(cat "$RUN/$f.pid")"
    kill "$pid" 2>/dev/null || true
    rm -f "$RUN/$f.pid"
  fi
done
# 兜底按端口关闭本项目端口
for port in 8080 5273 5274 5275 5276 5277; do
  pid="$(lsof -tiTCP:$port -sTCP:LISTEN 2>/dev/null | head -1 || true)"
  [ -n "$pid" ] && kill "$pid" 2>/dev/null || true
done
docker stop "${MYSQL_NAME:-somtop-mysql-local}" "${REDIS_NAME:-somtop-redis-local}" >/dev/null 2>&1 || true
echo "已停止后端/前端与 MySQL/Redis（数据仍在 Docker volume / 容器中）"
