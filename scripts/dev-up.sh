#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN="$ROOT/.run"
mkdir -p "$RUN"
if [ -z "${DB_NAME:-}" ] && [ -f "$RUN/db-name" ]; then
  DB_NAME="$(cat "$RUN/db-name")"
fi
DB_NAME="${DB_NAME:-somtop}"
if [ -z "${LAN_IP:-}" ]; then
  default_iface="$(route -n get default 2>/dev/null | awk '/interface:/{print $2; exit}' || true)"
  LAN_IP="$(ipconfig getifaddr "${default_iface:-en0}" 2>/dev/null || true)"
fi
H5_BASE_URL="${H5_BASE_URL:-http://${LAN_IP:-localhost}:5276}"
MYSQL_NAME="${MYSQL_NAME:-somtop-mysql-local}"
REDIS_NAME="${REDIS_NAME:-somtop-redis-local}"
MYSQL_PORT="${MYSQL_PORT:-3307}"
REDIS_PORT="${REDIS_PORT:-6380}"
DB_PASSWORD="${DB_PASSWORD:-test}"

command -v docker >/dev/null || { echo "缺少 Docker，请先安装 Docker Desktop / Colima"; exit 1; }
command -v java >/dev/null || { echo "缺少 Java 17"; exit 1; }
command -v mvn >/dev/null || { echo "缺少 Maven 3.9+"; exit 1; }
command -v node >/dev/null || { echo "缺少 Node.js 20+"; exit 1; }

echo "== 1/4 启动 MySQL / Redis =="
if ! docker inspect "$MYSQL_NAME" >/dev/null 2>&1; then
  docker run -d --name "$MYSQL_NAME" \
    -e MYSQL_ROOT_PASSWORD="$DB_PASSWORD" -e MYSQL_DATABASE=somtop -e TZ=Asia/Shanghai \
    -p "${MYSQL_PORT}:3306" mysql:8.0 >/dev/null
else
  mapped="$(docker port "$MYSQL_NAME" 3306/tcp 2>/dev/null | head -1 | sed 's/.*://' || true)"
  if [ -n "$mapped" ] && [ "$mapped" != "$MYSQL_PORT" ]; then
    echo "错误：$MYSQL_NAME 已存在但映射端口为 $mapped，不是 $MYSQL_PORT"
    echo "请使用 MYSQL_PORT=$mapped，或 docker rm -f $MYSQL_NAME 后重试"
    exit 1
  fi
  docker start "$MYSQL_NAME" >/dev/null 2>&1 || true
fi
if ! docker inspect "$REDIS_NAME" >/dev/null 2>&1; then
  docker run -d --name "$REDIS_NAME" -p "${REDIS_PORT}:6379" redis:7 >/dev/null
else
  mapped="$(docker port "$REDIS_NAME" 6379/tcp 2>/dev/null | head -1 | sed 's/.*://' || true)"
  if [ -n "$mapped" ] && [ "$mapped" != "$REDIS_PORT" ]; then
    echo "错误：$REDIS_NAME 已存在但映射端口为 $mapped，不是 $REDIS_PORT"
    echo "请使用 REDIS_PORT=$mapped，或 docker rm -f $REDIS_NAME 后重试"
    exit 1
  fi
  docker start "$REDIS_NAME" >/dev/null 2>&1 || true
fi
printf "等待 MySQL"
for i in $(seq 1 60); do
  if docker exec "$MYSQL_NAME" mysqladmin ping -uroot -p"$DB_PASSWORD" --silent >/dev/null 2>&1; then break; fi
  printf "."; sleep 1
  [ "$i" = 60 ] && { echo; echo "MySQL 未就绪，查看 docker logs $MYSQL_NAME"; exit 1; }
done
echo " OK"

echo "== 2/4 构建后端 =="
cd "$ROOT/server"
if [ ! -f target/somtop-server-0.1.0-SNAPSHOT.jar ] || [ pom.xml -nt target/somtop-server-0.1.0-SNAPSHOT.jar ] || find src -type f -newer target/somtop-server-0.1.0-SNAPSHOT.jar -print -quit | grep -q .; then
  JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 17 2>/dev/null || true)}" mvn -q -DskipTests package
fi

echo "== 3/4 启动后端 :8080 =="
if curl -fsS --max-time 2 http://127.0.0.1:8080/actuator/health >/dev/null 2>&1 \
  && [ "$(cat "$RUN/h5-base-url" 2>/dev/null || true)" != "$H5_BASE_URL" ]; then
  running_pid="$(lsof -tiTCP:8080 -sTCP:LISTEN 2>/dev/null | head -1 || true)"
  owned_pid="$(cat "$RUN/backend.pid" 2>/dev/null || true)"
  if [ -z "$running_pid" ] || [ "$running_pid" != "$owned_pid" ]; then
    echo "8080 已由其他后端占用，无法安全更新手机访问地址；请先停止该进程"
    exit 1
  fi
  echo "手机访问地址已变化，重启后端并刷新 H5 测试座位码"
  kill "$owned_pid"
  for i in $(seq 1 30); do
    [ -z "$(lsof -tiTCP:8080 -sTCP:LISTEN 2>/dev/null | head -1 || true)" ] && break
    sleep 1
  done
  if [ -n "$(lsof -tiTCP:8080 -sTCP:LISTEN 2>/dev/null | head -1 || true)" ]; then
    echo "旧后端未能退出，请检查 :8080"
    exit 1
  fi
fi
if ! curl -fsS --max-time 2 http://127.0.0.1:8080/actuator/health >/dev/null 2>&1; then
  SERVER_PORT=8080 SPRING_PROFILES_ACTIVE=local \
  DB_HOST=127.0.0.1 DB_PORT="$MYSQL_PORT" DB_NAME="$DB_NAME" DB_USER=root DB_PASSWORD="$DB_PASSWORD" \
  REDIS_HOST=127.0.0.1 REDIS_PORT="$REDIS_PORT" \
  H5_BASE_URL="$H5_BASE_URL" SOMTOP_SMS_COOLDOWN_SECONDS="${SOMTOP_SMS_COOLDOWN_SECONDS:-0}" \
  JWT_SECRET="${JWT_SECRET:-local-dev-secret-change-me-32-bytes-minimum}" \
  nohup java -Duser.timezone=Asia/Shanghai -jar target/somtop-server-0.1.0-SNAPSHOT.jar \
  > "$RUN/backend.log" 2>&1 &
  echo $! > "$RUN/backend.pid"
  for i in $(seq 1 40); do
    curl -fsS --max-time 2 http://127.0.0.1:8080/actuator/health >/dev/null 2>&1 && break
    sleep 1
    [ "$i" = 40 ] && { echo "后端启动失败，查看 $RUN/backend.log"; exit 1; }
  done
fi
printf '%s\n' "$H5_BASE_URL" > "$RUN/h5-base-url"
echo "后端 UP"

echo "== 4/4 启动四端前端 =="
cd "$ROOT/web"
if [ ! -d node_modules ]; then npm ci; fi
start_web() {
  local name="$1" port="$2"
  if curl -fsS --max-time 2 "http://127.0.0.1:${port}/" >/dev/null 2>&1; then echo "$name 已运行 :$port"; return; fi
  (cd "$ROOT/web/apps/$name" && nohup npx vite --host 0.0.0.0 --port "$port" --strictPort > "$RUN/$name.log" 2>&1 & echo $! > "$RUN/$name.pid")
  sleep 1
}
start_web admin 5273
start_web platform 5274
start_web dealer 5275
start_web customer 5276
if ! python3 -c 'import pymysql' >/dev/null 2>&1; then
  echo "MTT 测试工具需要 PyMySQL：python3 -m pip install pymysql"
elif ! curl -fsS --max-time 2 http://127.0.0.1:5277/ >/dev/null 2>&1; then
  DB_NAME="$DB_NAME" MYSQL_PORT="$MYSQL_PORT" DB_PASSWORD="$DB_PASSWORD" \
    nohup python3 "$ROOT/scripts/mtt-test-tool.py" > "$RUN/mtt-test-tool.log" 2>&1 &
  echo $! > "$RUN/mtt-test-tool.pid"
fi
sleep 3

cat <<EOF

============================================================
SOMTOP 本地环境已启动

项目目录   $ROOT
当前分支   $(git -C "$ROOT" branch --show-current 2>/dev/null || echo unknown)

管理后台   http://localhost:5273/
平台运营   http://localhost:5274/
荷官 H5    http://localhost:5275/
顾客 H5    http://localhost:5276/
MTT 测试   http://localhost:5277/
手机顾客端 $H5_BASE_URL/
后端健康   http://localhost:8080/actuator/health
本地数据库 $DB_NAME

管理后台   somtop / hzmm / 34341234  （超级管理员）
            somtop / admin / admin123 （老板）
平台运营   hzmm / 34341234 / MFA 123456
店长       somtop / manager / manager123 （荷官 H5 总控入口）
荷官       somtop / dealer / dealer123
顾客       门店 11 / 13800000000 / 获取验证码后 123456

日志：$RUN/
停止：./scripts/dev-down.sh
============================================================
EOF
