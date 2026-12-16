# STARRIVER 星河酒馆四端系统

Java 17 + Spring Boot 3.3 + Vue 3 的 STARRIVER 四端系统：管理后台、平台运营、荷官 H5、顾客 H5。  
本 README 面向**第一次拿到代码、需要在本地部署运行**的同学。

- 代码仓库：<https://github.com/JimmylearningCoding/jiuguan>
- 设计规范：`design-spec/index.html`（随项目资料包提供，不在本仓库内）
- 生产上线方案：[docs/M10_PLAN.md](docs/M10_PLAN.md)（未实施）
- 多租户 SaaS 演进准备：[docs/SAAS_MULTI_TENANT_READINESS.md](docs/SAAS_MULTI_TENANT_READINESS.md)
- 四端 UI 重构记录：[docs/UI_REDESIGN.md](docs/UI_REDESIGN.md)

> 当前是本地开发/演示环境，**不要直接暴露公网**。演示账号、本地 MFA 配置、短信 debugCode 等演示机制都必须在生产关闭。

## 一、技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.3.5、Spring Security 6、MyBatis-Plus、Flyway |
| 数据库 | MySQL 8.0 |
| 缓存 | Redis 7 |
| 前端 | Vue 3、Vite、TypeScript、Element Plus / Vant（H5 部分自绘） |
| 部署 | 单机 Docker Compose + Nginx（生产模式）；本地开发用 Docker + Vite |

## 队友分支合并

已合并 `Leong4/jiuguan` 的 `codex/admin-main-flow`，主要带入：

- 后台模板运行时、名次奖励与旧模板游戏卡兼容
- 单桌盲注时钟和荷官端翻页/时钟控制
- 单桌按掉落顺序自动结算
- 荷官一桌一赛认领限制
- 酒水订单绑定比赛牌桌，荷官只能交付本人负责桌
- 未付款座位过期回收、在场玩家禁止换座
- 后台订单商品明细、6 点营业日营业额
- V31/V32/V33/V34 迁移
- V34 游戏卡独立资产类型

2026-12-14 又合并了 PR #1 `Leong4/jiuguan` 的 `codex/mtt-handpicked-table-move`：

- MTT 多桌手动拼桌、搬桌
- MTT 自动结算
- 拼桌后关闭来源桌
- 空 MTT 牌桌自动关闭，至少保留最后一张开放桌
- 荷官牌桌权限刷新和启动身份展示
- V35/V36/V37 迁移

## 二、环境要求

请先确认本机有：

```bash
java -version      # 17
mvn -v             # 3.9+
node -v            # 22 LTS 推荐（20 也可构建，但 Element Plus 依赖可能警告）
npm -v             # 10+
docker -v          # Docker Desktop / Colima
docker compose version
python3 --version  # 可选，运行 smoke 脚本
```

macOS 安装建议：

```bash
brew install --cask temurin@17
brew install maven node docker
# 或使用 Docker Desktop / OrbStack / Colima
```

Node 版本建议使用 22 LTS；Node 20 可以运行，但安装依赖时可能看到 `@vueuse/core` engine 警告。

Windows 建议使用 WSL2 + Ubuntu，按上面的 Linux 依赖安装；不要直接依赖 Windows 原生路径。

## 三、快速启动（推荐）

### 1. 克隆代码

```bash
git clone https://github.com/JimmylearningCoding/jiuguan.git
cd jiuguan
```

### 2. 一键本地启动

```bash
chmod +x scripts/dev-up.sh scripts/dev-down.sh
./scripts/dev-up.sh
```

脚本会自动：

1. 启动 MySQL 8（本机 `3307`）和 Redis 7（本机 `6380`）；
2. 如果后端 jar 不存在则执行 `mvn -DskipTests package`；
3. 启动后端 `8080`，等待 `/actuator/health`；
4. 安装前端依赖（如无 `node_modules`）并启动四端：
   - 管理后台 `5273`
   - 平台运营 `5274`
   - 荷官 H5 `5275`
   - 顾客 H5 `5276`。

首次启动需要下载 Maven/npm 依赖，时间会久一点。

### 3. 打开四端

| 端 | 地址 |
| --- | --- |
| 管理后台 | <http://localhost:5273/> |
| 平台运营 | <http://localhost:5274/> |
| 荷官 H5 | <http://localhost:5275/> |
| 顾客 H5 | <http://localhost:5276/> |
| 后端健康检查 | <http://localhost:8080/actuator/health> |

### 4. 停止

```bash
./scripts/dev-down.sh
```

数据仍在 Docker 容器/volume 里；再次 `./scripts/dev-up.sh` 会复用。

## 四、演示账号（仅本地）

### 管理后台

```text
地址：http://localhost:5273/
租户码：somtop

超级管理员（本人）：hzmm / 34341234
老板：admin / admin123
店长：manager / manager123
```

管理后台右上角「切换账号」会退出并预填 `hzmm`，输入密码即可切换。

### 平台运营

```text
地址：http://localhost:5274/
账号：platform / platform123

或：hzmm / 34341234

平台 MFA 当前暂时关闭；TOTP 代码/MFA 配置保留供后续恢复。
```

### 荷官 H5

```text
地址：http://localhost:5275/
租户码：somtop
账号：dealer
密码：dealer123
```

### 顾客 H5

```text
地址：http://localhost:5276/
门店 ID：11
手机号：13800000000
验证码：点击「获取」，本地页面显示 123456
```

### 账号权限说明

- `hzmm`：门店 `SUPER_ADMIN`，权限 `*:*:*`；同时是平台 `SUPER_ADMIN`。
- `admin`：门店 `OWNER`。
- `manager`：门店 `MANAGER`。
- `dealer`：门店 `DEALER`，现场比赛/订单操作。
- `platform`：平台 `SUPER_ADMIN`。

生产必须修改所有演示密码；当前平台 MFA 暂时关闭；短信回显必须关闭。

## 五、手工启动（不用脚本）

### 1. MySQL / Redis

```bash
docker run -d --name somtop-mysql-local \
  -e MYSQL_ROOT_PASSWORD=test \
  -e MYSQL_DATABASE=somtop \
  -e TZ=Asia/Shanghai \
  -p 3307:3306 mysql:8.0

docker run -d --name somtop-redis-local \
  -p 6380:6379 redis:7
```

等待 MySQL ready：

```bash
docker exec somtop-mysql-local mysqladmin ping -uroot -ptest
```

### 2. 后端

```bash
cd server
export JAVA_HOME=$(/usr/libexec/java_home -v 17 2>/dev/null || echo "$JAVA_HOME")
mvn -DskipTests package

SERVER_PORT=8080 SPRING_PROFILES_ACTIVE=local \
  DB_HOST=127.0.0.1 DB_PORT=3307 DB_NAME=somtop DB_USER=root DB_PASSWORD=test \
  REDIS_HOST=127.0.0.1 REDIS_PORT=6380 \
  JWT_SECRET=local-dev-secret-change-me-32-bytes-minimum \
  java -Duser.timezone=Asia/Shanghai -jar target/somtop-server-0.1.0-SNAPSHOT.jar
```

看到 `Started SomtopApplication`，再检查：

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

Flyway 会自动执行 `V1`–`V22`，**不要手工建表**。

### 3. 前端

新开一个终端：

```bash
cd web
npm ci
npm run dev:admin     # 默认 5173
npm run dev:platform  # 默认 5174
npm run dev:dealer    # 默认 5175
npm run dev:customer  # 默认 5176
```

或指定端口：

```bash
cd web/apps/admin && npx vite --host 0.0.0.0 --port 5273 --strictPort
```

四个前端的 `vite.config.ts` 已把 `/api` 代理到 `http://127.0.0.1:8080`。

## 六、H5 公开首页与默认演示

- 顾客 H5 未登录可浏览门店首页、活动和比赛；`GET /api/v1/customer/public/home?storeId=11`。
- V28 默认生成游戏卡、198 元体验套餐（5 张游戏卡 + 2 张酒卡）和 `H5 体验赛` SNG 模板；V29 增加顾客注册完成状态，首次登录必须完成昵称/头像注册。
- 已有游戏卡允许直接报名，不强制重复购买套餐。
- POS 退款/补单、饮品取消返卡继续安全拒绝，由店长人工处理。

## 七、运行 smoke 测试

后端启动后：

```bash
cd server
for n in 1 2 3 4 5 6 7 8 9; do
  BASE_URL=http://127.0.0.1:8080 python3 scripts/m${n}_smoke.py
done
BASE_URL=http://127.0.0.1:8080 python3 scripts/redesign_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/super_admin_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/catalog_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/qr_sms_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/notice_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/battle_template_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/battle_records_seats_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/gift_rank_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/wine_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/business_data_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/report_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/worklog_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/user_role_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/player_binding_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/customer_registration_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/customer_battle_rooms_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/asset_cards_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/player_rank_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/player_list_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/dashboard_metrics_smoke.py
```

H5 合并后 smoke 契约已按新规则改造（含顾客即玩家/注册；工时套件无可编辑比赛时做只读回退）；测试服务使用：

```bash
SOMTOP_SMS_COOLDOWN_SECONDS=0
```

（生产默认仍为 60 秒，仅测试环境关闭频控。）预期：

```text
M1 46 / M2 29 / M3 48 / M4 34 / M5 26
M6 15 / M7 20 / M8 22 / M9 17
UI 重构 16 / 超级管理员 10 / 商品配置 12
二维码/座位码 8 / 公告管理 13 / 比赛模板 7
比赛记录/座位管理 10 / 礼包/段位 14
酒卡与酒水套餐 11 / 经营数据汇总 9
报表导出 11 / 工时明细 6+ / 用户/角色 20
顾客即玩家 10 / 顾客注册 10 / 顾客桌况 9 / 资产类型 14 / 玩家排位 8 / 玩家列表 9 / 运营总览指标 10
合计 474 PASS
```

H5 分支后端单元测试另有：

```text
89 PASS
```

顾客重新登录会同步更新玩家列表“最近登录”时间；顾客报名按钮不再依赖页面缓存的游戏卡余额，点击时会拉取服务端最新余额，并在 POS 到账后自动刷新；顾客刷新令牌补齐租户上下文；H5 比赛工具栏明确显示游戏卡/酒卡余额，报名截止后占座也会立即提示；比赛开局现在至少需要 2 人落座，避免单桌仅 1 人开局后无法按掉落顺序自动结算；未结算比赛作废会按本场报名/Rebuy/Add-on 流水退回游戏卡，并记录 BATTLE_REFUND；V34 玩家列表已补充当前段位/积分/排名、冠亚季军、参赛次数、前三率、最近登录、ID/名称/手机号筛选分页；编辑玩家改为弹窗，支持名称、手机号和特殊分调整（同步当前赛季积分榜）；后台增加已访问页面 Tab 栏，支持切换、关闭和刷新后恢复；全局字体基准从 14px 提升到 15px，表格、按钮、输入框和导航同步放大；左侧菜单字号提升到 15px，分组标题和门店切换同步放大；运营总览的段位榜大屏/荣誉榜大屏/刷新数据已移到页面标题栏右侧，与页面容器水平对齐；运营总览已将 Current Store / Store Logo / 门店二维码 / 积分模式这一栏移到页面最上方；运营总览新增经营数据区：今日订单、今日新增玩家、今日比赛、当前参赛人数、余额总额、欠费余额、酒卡存量、有效礼包、礼包剩余量、7 天内到期礼包、未退款关闭订单；指标卡采用左侧图标、顶部彩色描边和独立大数值样式；顾客即玩家、注册/头像、公开首页、6/9/10 座桌况、荷官桌位、自动落座与刷新已验证构建。

> smoke 会写入演示数据；不要拿它跑生产库。

## 八、构建前端

```bash
cd web
npm ci
npm run build:admin
npm run build:platform
npm run build:dealer
npm run build:customer
```

产物：

```text
web/apps/admin/dist
web/apps/platform/dist
web/apps/dealer/dist
web/apps/customer/dist
```

## 九、Docker + Nginx 生产式部署（先看注意事项）

生产部署前必须准备：

- 域名：`manager` / `dlr` / `huc` / `platform` 四个子域名；
- HTTPS 证书：`deploy/nginx/certs/fullchain.pem`、`privkey.pem`；
- 32 字节以上随机 `JWT_SECRET`；
- MySQL/Redis 强密码；
- 生产短信服务商、COS/OSS（当前本地适配器，生产待接）。

### 1. 构建后端镜像

```bash
cd server
mvn clean -DskipTests package
docker build -t somtop/server:latest .
```

### 2. 构建前端并放入 Nginx 目录

```bash
cd ../web
npm ci
npm run build:admin
npm run build:platform
npm run build:dealer
npm run build:customer

mkdir -p ../deploy/dist/{manager,platform,dealer,customer}
cp -R apps/admin/dist/*     ../deploy/dist/manager/
cp -R apps/platform/dist/*  ../deploy/dist/platform/
cp -R apps/dealer/dist/*    ../deploy/dist/dealer/
cp -R apps/customer/dist/*  ../deploy/dist/customer/
```

### 3. 配置环境变量

```bash
cd ../deploy
cp .env.example .env
# 修改 .env 中所有 change-me 值
```

至少修改：

```text
JWT_SECRET
MYSQL_ROOT_PASSWORD
DB_PASSWORD
REDIS_PASSWORD
```

### 4. 改 Nginx 域名/证书

`deploy/nginx/conf.d/somtop.conf` 当前是 `*.example.com`，需要替换成真实域名，并把证书放到 `deploy/nginx/certs/`。

### 5. 启动

```bash
cd deploy
docker compose --env-file .env up -d
docker compose --env-file .env ps
docker compose --env-file .env logs -f app
```

访问 `https://manager.你的域名/`、`https://dlr.你的域名/`、`https://huc.你的域名/`、`https://platform.你的域名/`。

> 没有域名/证书时，不要直接起这套 Nginx；用「快速启动」的 Vite 模式即可。

## 十、目录结构

```text
jiuguan/
├── server/                 # Spring Boot 后端
│   ├── src/main/java/com/somtop/
│   ├── src/main/resources/db/migration/  # Flyway V1–V37
│   ├── scripts/            # smoke 脚本
│   └── Dockerfile
├── web/                    # npm workspaces
│   ├── apps/admin
│   ├── apps/platform
│   ├── apps/dealer
│   ├── apps/customer
│   └── packages/api-client|ui|utils
├── deploy/                 # docker-compose / nginx / .env.example
├── docs/                   # 实施报告、UI 记录、M10 方案
├── openapi/                # OpenAPI 摘要
└── scripts/dev-up.sh
    scripts/dev-down.sh
```

## 十一、常见问题

### 1. `Connection refused` / 后端启动失败

```bash
docker ps -a | grep somtop
docker logs somtop-mysql-local
docker logs somtop-redis-local
```

MySQL 首次初始化需要 20–60 秒，等 `mysqladmin ping` 成功再启动后端。

### 2. 端口被占用 / 旧容器端口不一致

如果已有 `somtop-mysql-local` 容器但映射的是 3308 等其他端口，`dev-up.sh` 会复用旧容器，导致后端按 3307 连接失败。先确认：

```bash
docker port somtop-mysql-local
docker port somtop-redis-local
```

要么用对应端口启动：

```bash
MYSQL_PORT=3308 REDIS_PORT=6381 ./scripts/dev-up.sh
```

要么删除旧容器重建（会清空本地数据）：

```bash
docker rm -f somtop-mysql-local somtop-redis-local
./scripts/dev-up.sh
```

### 3. 端口被占用

```bash
lsof -nP -iTCP:8080 -sTCP:LISTEN
lsof -nP -iTCP:5273 -sTCP:LISTEN
```

换端口时，后端改 `SERVER_PORT`，前端用 `npx vite --port 52xx`，并确认 `vite.config.ts` 的代理仍是 `127.0.0.1:8080`。

### 4. 登录 401 / 验证码错误

- 管理后台租户码必须是 `somtop`；
- 本地顾客验证码看页面上的 debugCode，或等 5 分钟重新获取；
- 平台账号当前无需 MFA；密码区分大小写；
- 密码区分大小写。

### 5. 前端改了没生效

- 强制刷新 `Cmd+Shift+R` / `Ctrl+Shift+R`；
- 顾客/荷官 PWA 在开发模式不应注册 Service Worker；
- 确认 Vite 进程已重启。

### 6. Flyway 迁移失败

不要手工改已经执行过的 V 文件；本地可重建（**会清空数据**）：

```bash
./scripts/dev-down.sh
docker rm -f somtop-mysql-local somtop-redis-local
./scripts/dev-up.sh
```

生产环境禁止用 `down -v` 清库。

### 7. 图片上传 404

图片默认保存在 `server/uploads`，通过 `/uploads/**` 访问。确认后端工作目录是 `server/`，并且 `somtop.upload.dir` 未被改到不存在的位置。

## 十二、安全提醒

- 本仓库的账号、密码、短信 debugCode 等都是**演示数据**。
- 不要将 `.env`、真实密钥、生产数据库备份提交到 GitHub。
- 上公网前必须关闭：短信 debugCode、演示账号；平台 MFA 当前暂时关闭，后续恢复时再启用。
- 生产需补：COS/OSS、短信服务商、限流、权限缓存、备份恢复、监控告警、CI/CD。
- 详细上线方案见 [docs/M10_PLAN.md](docs/M10_PLAN.md)。

## 十三、相关文档

- [本地部署与账号](docs/LOCAL_DEPLOY.md)
- [四端 UI 重构记录](docs/UI_REDESIGN.md)
- [商品配置模块复刻记录](docs/CATALOG_MODULE.md)
- [二维码 / 座位码 / 真实短信](docs/QR_SMS.md)
- [公告管理模块复刻记录](docs/NOTICE_MODULE.md)
- [比赛配置/模板管理复刻记录](docs/BATTLE_TEMPLATE_MODULE.md)
- [比赛记录/座位管理复刻记录](docs/BATTLE_RECORDS_SEATS.md)
- [礼包管理/段位系统复刻记录](docs/GIFT_RANK_MODULES.md)
- [酒卡与酒水套餐复刻记录](docs/WINE_PACKAGES_MODULE.md)
- [经营数据汇总复刻记录](docs/BUSINESS_DATA_MODULE.md)
- [报表导出复刻记录](docs/REPORT_EXPORT_MODULE.md)
- [工时明细复刻记录](docs/WORKLOG_MODULE.md)
- [用户列表与角色列表复刻记录](docs/USER_ROLE_MODULE.md)
- [时间输入规范：公告/比赛/平台到期日](docs/NOTICE_MODULE.md#八时间输入改造)
- [M9 实施报告](docs/M9_IMPLEMENTATION.md)
- [M10 生产上线方案](docs/M10_PLAN.md)
- [TSD 评审](docs/TSD_REVIEW.md)
