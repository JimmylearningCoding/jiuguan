# 本地部署与访问说明

**部署时间**：2026-12-09  
**环境**：macOS + Docker + Java 17 + Node/Vite  
**用途**：本地演示/联调，不是生产部署。

## 一、访问地址

| 端 | 地址 | 说明 |
| --- | --- | --- |
| 管理后台 | http://localhost:5273/ | 老板/店长 |
| 平台运营 | http://localhost:5274/ | 平台超级管理员 |
| 荷官 H5 | http://localhost:5275/ | 手机/PWA |
| 顾客 H5 | http://localhost:5276/ | 手机/PWA |
| 后端健康检查 | http://localhost:8080/actuator/health | `UP` |

局域网访问（同一 Wi-Fi）：把 `localhost` 换成 `192.168.3.103`。

## 二、演示账号

### 管理后台 `http://localhost:5273`

| 项 | 值 |
| --- | --- |
| 租户码 | `somtop` |
| 老板 | `admin` / `admin123` |
| 超级管理员（本人） | `hzmm` / `34341234` |
| 店长 | `manager` / `manager123` |

> `hzmm` 同时拥有门店 `SUPER_ADMIN`（`*:*:*`）与平台 `SUPER_ADMIN`。管理后台右上角「切换账号」会退出并预填 `hzmm`，输入密码即可查看超级管理员视角。

### 平台运营 `http://localhost:5274`

| 项 | 值 |
| --- | --- |
| 账号 | `platform` |
| 密码 | `platform123` |
| MFA | `123456`（本地绕过） |
| 超级管理员（本人） | `hzmm` / `34341234` / MFA `123456` |

### 荷官 H5 `http://localhost:5275`

| 项 | 值 |
| --- | --- |
| 租户码 | `somtop` |
| 账号 | `dealer` |
| 密码 | `dealer123` |

### 顾客 H5 `http://localhost:5276`

| 项 | 值 |
| --- | --- |
| 门店 ID | `11` |
| 手机号 | `13800000000` |
| 验证码 | 点击「获取」后，页面显示本地 debugCode `123456` |

## 三、已准备的演示数据

- 门店：听花酒馆（桥南店）。
- 玩家：`1005204` 等 4 人；演示顾客已绑定 `1005204`。
- 比赛：
  - 「今晚听雨赛」进行中，1 桌，玩家已落座；
  - 「昨日冠军赛」已结算，产生工时。
- 订单：顾客自提单 1 笔，已 CASH 收款，状态「待处理」。
- 礼包：新人礼包、冠军礼包、限定徽章礼包；实物库存 10。
- 段位：S1 赛季，演示顾客 42 分「璀璨钻石」。

## 四、当前运行的服务

| 服务 | 端口 | 进程/容器 |
| --- | --- | --- |
| MySQL 8 | 3308 | `somtop-mysql-local` |
| Redis 7 | 6381 | `somtop-redis-local` |
| Java 后端 | 8080 | `java -jar ...`，日志 `/tmp/somtop-local-app.log` |
| 管理后台 | 5273 | Vite，日志 `/tmp/somtop-admin.log` |
| 平台端 | 5274 | Vite，日志 `/tmp/somtop-platform.log` |
| 荷官端 | 5275 | Vite，日志 `/tmp/somtop-dealer.log` |
| 顾客端 | 5276 | Vite，日志 `/tmp/somtop-customer.log` |

## 五、启停命令

### 停止

```bash
# 前端/后端
for p in 8080 5273 5274 5275 5276; do
  pid=$(lsof -tiTCP:$p -sTCP:LISTEN 2>/dev/null | head -1)
  [ -n "$pid" ] && kill "$pid"
done

# 数据库
docker stop somtop-mysql-local somtop-redis-local
```

### 重新启动

```bash
docker start somtop-mysql-local somtop-redis-local

cd /Users/heziming/jiuguan_java/server
SERVER_PORT=8080 SPRING_PROFILES_ACTIVE=local \
  DB_HOST=127.0.0.1 DB_PORT=3308 DB_NAME=somtop DB_USER=root DB_PASSWORD=test \
  REDIS_HOST=127.0.0.1 REDIS_PORT=6381 \
  JWT_SECRET=local-test-secret-32-bytes-minimum-123456 \
  nohup java -Duser.timezone=Asia/Shanghai -jar target/somtop-server-0.1.0-SNAPSHOT.jar \
  >/tmp/somtop-local-app.log 2>&1 &

cd /Users/heziming/jiuguan_java/web
nohup npm run dev:admin -- --host 0.0.0.0 --port 5273 >/tmp/somtop-admin.log 2>&1 &
nohup npm run dev:platform -- --host 0.0.0.0 --port 5274 >/tmp/somtop-platform.log 2>&1 &
nohup npm run dev:dealer -- --host 0.0.0.0 --port 5275 >/tmp/somtop-dealer.log 2>&1 &
nohup npm run dev:customer -- --host 0.0.0.0 --port 5276 >/tmp/somtop-customer.log 2>&1 &
```

> 当前为 Vite 开发服务，改前端代码会热更新；生产需 `npm run build:*` 后由 Nginx 托管。

## 六、演示路线建议

1. **管理后台**：运营总览 → 玩家管理 → 礼包 → 财务 → 榜单/段位 → 订单管理。
2. **荷官 H5**：登录 → 今晚听雨赛 → 桌位/玩家 → 酒水订单 → 礼包核销（输入 `GIFT-DEMO-001` 会提示已核销；可先用后台给玩家发新礼包）。
3. **顾客 H5**：手机号登录 → 首页 → 荣誉榜本周/本月 → 段位权益 → 服务点单 → 我的礼包。
4. **平台运营**：看板 → 开店向导 → 套餐/账单 → 功能授权 → 平台审计。

## 七、注意

- 这是本地开发环境，不能直接暴露公网。
- 演示密码/本地 MFA/debugCode 仅限本地。
- MySQL/Redis 数据在 Docker 容器内，删除容器会清空数据。
- 图片上传保存在 `server/uploads`。
