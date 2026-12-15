# 云生产运维与操作手册

**环境**：阿里云 ECS `8.148.195.31`（`ssh shangshui`）  
**生产分支**：`prod/aliyun`  
**生产库**：`somtop_prod`  
**部署目录**：`/opt/somtop`  
**更新日期**：2026-12-14

本文档面向日常运维、发版、备份、回滚和故障排查。角色验收步骤见 [PRODUCTION_ROLE_ACCEPTANCE.md](PRODUCTION_ROLE_ACCEPTANCE.md)。

## 一、生产拓扑

```text
Internet
  ├── https://manager.shangshui.online
  ├── https://dlr.shangshui.online
  ├── https://huc.shangshui.online
  └── https://platform.shangshui.online
                │
                ▼
             Caddy :80/:443
                │
                ├── /api/*  → 127.0.0.1:8080
                ├── /uploads/* → /opt/somtop/uploads
                └── 静态文件 → /opt/somtop/web/*
                                │
                                ▼
                         somtop.service
                                │
                  ┌─────────────┴─────────────┐
                  ▼                           ▼
             MySQL somtop_prod          Redis + password
```

服务：

```text
caddy.service       80/443，HTTPS、静态、反向代理
somtop.service      127.0.0.1:8080，Spring Boot
mysql.service       127.0.0.1:3306
redis-server.service 127.0.0.1:6379
```

旧服务：

```text
yshop-candidate     inactive + disabled，文件/数据库保留
nginx               inactive + disabled，旧 18443 站点停用
```

## 二、凭据与安全

生产凭据文件：

```bash
ssh shangshui
cat ~/somtop-prod-credentials.txt
```

权限：

```text
600 admin:admin
```

内容包括老板、店长、荷官、平台账号密码和平台 TOTP secret/URI（MFA 当前暂时关闭，secret 保留供后续恢复）。不要：

- 提交到 Git；
- 发到群聊或工单；
- 写入前端代码；
- 截图公开展示；
- 复用本地 `admin123` 等演示密码。

服务端敏感配置：

```text
/etc/somtop/somtop.env         root:root 0600
/root/somtop-prod-credentials.txt  root 0600
/root/somtop-prod-secrets.env      root 0600（初始化用，保留给恢复/轮换）
```

生产安全开关：

```text
SOMTOP_SECURITY_COOKIE_SECURE=true
SMS_PROVIDER=aliyun（真实短信已接通，旧测试码已关闭）
SOMTOP_SMS_EXPOSE_CODE=false
SERVER_ADDRESS=127.0.0.1
QR_ENV=release
```

## 三、日常检查

### 3.1 一键健康检查

```bash
ssh shangshui
curl -fsS http://127.0.0.1:8080/actuator/health
sudo systemctl is-active somtop caddy mysql redis-server
sudo ss -lntp | grep -E ':(80|443|8080|3306|6379)\b'
```

期望：

```text
{"status":"UP"}
somtop/caddy/mysql/redis-server 均 active
8080 只监听 127.0.0.1
```

### 3.2 四端 HTTPS 检查

```bash
for h in manager dlr huc platform; do
  curl -sS -o /dev/null -w "$h %{http_code}\n" "https://$h.shangshui.online/"
done
```

期望全部 `200`。

### 3.3 Caddy 证书检查

```bash
sudo journalctl -u caddy -n 200 | grep -E 'certificate obtained|error|failed'
```

Caddy 会在 DNS 生效后自动申请和续期证书；不要手工改证书路径。

### 3.4 后端日志

```bash
sudo journalctl -u somtop -f
sudo journalctl -u somtop -n 200 --no-pager
```

重点看：

- `Started SomtopApplication`
- `Schema ... is up to date`
- `ERROR`
- `Exception`

### 3.5 Caddy 日志

```bash
sudo journalctl -u caddy -f
```

## 四、启停与重启

```bash
# 后端
sudo systemctl restart somtop
sudo systemctl stop somtop
sudo systemctl start somtop

# 反向代理
sudo systemctl reload caddy
sudo systemctl restart caddy

# 状态
sudo systemctl status somtop --no-pager
sudo systemctl status caddy --no-pager
```

重启后必须检查：

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
```

## 五、发版流程

生产更新只从 `prod/aliyun` 分支构建，不要直接从 `main` 覆盖生产配置。

### 5.1 本地构建

```bash
cd /Users/heziming/jiuguan_java
git switch prod/aliyun
git pull --ff-only origin prod/aliyun

cd server
mvn -q -DskipTests package

cd ../web
npm run build:admin
npm run build:platform
npm run build:dealer
npm run build:customer
```

### 5.2 发版前备份

```bash
ssh shangshui 'sudo /usr/local/sbin/somtop-backup'
```

同时保留当前 jar/静态目录，建议使用发布时间目录：

```text
/opt/somtop/releases/YYYYmmdd-HHMMSS/
```

### 5.3 上传

```bash
# 示例：先上传到 /tmp，再由 root 安装，避免直接覆盖运行文件
scp server/target/somtop-server-0.1.0-SNAPSHOT.jar shangshui:/tmp/somtop-server.jar
scp -r web/apps/admin/dist/. shangshui:/tmp/somtop-manager/
scp -r web/apps/platform/dist/. shangshui:/tmp/somtop-platform/
scp -r web/apps/dealer/dist/. shangshui:/tmp/somtop-dealer/
scp -r web/apps/customer/dist/. shangshui:/tmp/somtop-customer/
```

服务器安装：

```bash
sudo install -o somtop -g somtop -m 644 /tmp/somtop-server.jar /opt/somtop/server/somtop-server.jar
sudo rsync -a --delete /tmp/somtop-manager/ /opt/somtop/web/manager/
sudo rsync -a --delete /tmp/somtop-platform/ /opt/somtop/web/platform/
sudo rsync -a --delete /tmp/somtop-dealer/ /opt/somtop/web/dealer/
sudo rsync -a --delete /tmp/somtop-customer/ /opt/somtop/web/customer/
sudo chown -R somtop:somtop /opt/somtop/web /opt/somtop/server
sudo systemctl restart somtop
```

### 5.4 发版后验证

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
for h in manager dlr huc platform; do
  curl -sS -o /dev/null -w "$h %{http_code}\n" "https://$h.shangshui.online/"
done
sudo journalctl -u somtop -n 100 | grep -E 'ERROR|Started SomtopApplication'
```

## 六、数据库操作

### 6.1 连接

生产 MySQL 只监听回环地址，root 使用 socket 认证：

```bash
sudo mysql somtop_prod
```

应用账号：

```text
somtop_app@127.0.0.1
权限：somtop_prod.*
```

不要把应用账号改成 `%`，也不要把 3306 暴露到公网。

### 6.2 迁移

Flyway 在应用启动时自动执行。发版前备份，启动后检查：

```bash
sudo mysql -N -e "
SELECT version, description, success
FROM somtop_prod.flyway_schema_history
ORDER BY installed_rank DESC LIMIT 3;"
```

当前生产版本：`V37`。

### 6.3 禁止事项

- 不要在生产执行 `server/scripts/*smoke.py`。
- 不要 `DROP DATABASE somtop_prod`。
- 不要用本地 `somtop` 测试库覆盖生产。
- 不要手工修改 `flyway_schema_history` 来跳过失败迁移。

## 七、Redis

```bash
sudo systemctl status redis-server --no-pager
redis-cli -a "$(sudo sed -n 's/^requirepass //p' /etc/redis/redis.conf)" ping
```

预期 `PONG`。Redis 只用于缓存、验证码、刷新令牌等，不是业务主数据源；但验证码/会话丢失会造成登录影响。

## 八、备份与恢复

### 8.1 自动备份

cron：

```text
20 3 * * * /usr/local/sbin/somtop-backup
```

目录：

```text
/opt/somtop/backups/
├── db-YYYYmmdd-HHMMSS.sql.gz
├── uploads-YYYYmmdd-HHMMSS.tar.gz
└── config-YYYYmmdd-HHMMSS.tar.gz
```

保留 14 天。`config` 包含 Caddyfile、systemd 和 `somtop.env`，必须按敏感文件保护。

手动执行：

```bash
sudo /usr/local/sbin/somtop-backup
```

### 8.2 恢复演练（安全方式）

不要直接把 dump 导入生产库。先在临时库验证：

```bash
sudo mysql -e "DROP DATABASE IF EXISTS somtop_restore_check; CREATE DATABASE somtop_restore_check CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"

# 将 dump 中的 somtop_prod 替换为临时库名后导入
gunzip -c /opt/somtop/backups/db-YYYYmmdd-HHMMSS.sql.gz \
  | sed 's/`somtop_prod`/`somtop_restore_check`/g' \
  | sudo mysql

sudo mysql -N -e "SELECT COUNT(*) FROM somtop_restore_check.id_user;"
sudo mysql -e "DROP DATABASE somtop_restore_check;"
```

正式恢复必须：

1. 停止 `somtop`；
2. 备份当前库；
3. 导入 dump；
4. 启动并检查 Flyway/健康；
5. 验证账号、门店和关键表数量；
6. 记录恢复时间和数据截止点。

### 8.3 恢复目标

当前单机方案：

```text
RPO：24 小时（每日全备；未配置 binlog 增量）
RTO：2 小时内（单机恢复）
```

季度至少执行一次完整恢复演练；当前首次恢复演练尚未执行。

## 九、Caddy / DNS / HTTPS

### 9.1 DNS

四条 A 记录指向 `8.148.195.31`：

```text
manager.shangshui.online
dlr.shangshui.online
huc.shangshui.online
platform.shangshui.online
```

DNS 托管在阿里云云解析（HiChina）。

### 9.2 配置

```bash
sudo vi /etc/caddy/Caddyfile
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
```

生产配置源文件：

[deploy/prod/Caddyfile](../deploy/prod/Caddyfile)

注意：

- 不要用 `root * {args[0]}` 这类未展开的占位符；Caddy 版本不支持在该位置展开会导致 404。
- 不要删除 `/uploads` 或 `/api` handle。
- 证书自动续期，不要手工覆盖证书文件。

### 9.3 502/404 排查

```bash
sudo journalctl -u caddy -n 100
curl -sS -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/actuator/health
sudo ss -lntp | grep 8080
```

- `/` 404：静态 root 或 `try_files` 配置问题；
- `/api` 502：后端未启动/端口错误；
- HTTPS 证书错误：DNS、ACME 或 Caddy 日志。

## 十、短信开通

详细接入步骤见：[SMS_ACTIVATION.md](SMS_ACTIVATION.md)。

当前（2026-12-15 已接通）：

```text
SMS_PROVIDER=aliyun
ALIYUN_SMS_SIGN_NAME=广州利华上水
ALIYUN_SMS_TEMPLATE_CODE=SMS_512786417
```

已用真实短信验证顾客登录；`SOMTOP_SMS_FIXED_CODE=123456` 已删除。以后更换签名、模板或 AccessKey 时：

```bash
sudo vi /etc/somtop/somtop.env
```

配置：

```text
SMS_PROVIDER=aliyun
ALIYUN_SMS_ACCESS_KEY_ID=...
ALIYUN_SMS_ACCESS_KEY_SECRET=...
ALIYUN_SMS_SIGN_NAME=...
ALIYUN_SMS_TEMPLATE_CODE=...
ALIYUN_SMS_REGION_ID=cn-hangzhou
```

重启：

```bash
sudo systemctl restart somtop
```

验证：

1. 使用真实手机号请求验证码；
2. 确认响应不包含 `debugCode`；
3. 确认收到真实短信；
4. 完成顾客登录/注册；
5. 在 `huc` 域名完成预约/报名一次受控测试。

密钥只放在 `/etc/somtop/somtop.env`，不要提交 Git。

## 十一、对象存储

当前使用：

```text
/opt/somtop/uploads
```

Caddy 公开路径：

```text
/uploads/*
```

未来 OSS 配置模板：

[deploy/prod/oss.env.example](../deploy/prod/oss.env.example)

接入 OSS 前需要：

1. 实现/启用 OSS 存储适配器；
2. 迁移历史 `/uploads`；
3. 配置签名/访问控制；
4. 验证上传、读取、删除和备份。

## 十二、回滚

### 12.1 应用回滚

```bash
sudo systemctl stop somtop
sudo cp /opt/somtop/releases/<previous>/somtop-server.jar /opt/somtop/server/somtop-server.jar
sudo cp -a /opt/somtop/releases/<previous>/web/. /opt/somtop/web/
sudo chown -R somtop:somtop /opt/somtop/server /opt/somtop/web
sudo systemctl start somtop
curl -fsS http://127.0.0.1:8080/actuator/health
```

### 12.2 旧服务紧急恢复

旧服务和配置备份：

```text
/root/somtop-backup-20261214-174738/
```

恢复前确认业务窗口，不要在未评估时执行：

```bash
sudo systemctl enable --now yshop-candidate nginx
sudo install -m 644 /root/somtop-backup-20261214-174738/Caddyfile.old /etc/caddy/Caddyfile
sudo systemctl reload caddy
```

旧数据库 `yshop`、`yshop_candidate` 未删除，可作为最后回滚点；不要在生产切换前清理。

## 十三、生产变更记录建议

每次发版记录：

```text
时间：
分支/commit：
变更内容：
备份文件名：
Flyway 版本：
验证页面/API：
回滚点：
操作人：
```

当前生产分支：

```text
prod/aliyun
```

不要直接在 `main` 上提交生产配置；生产配置和部署说明只进入该分支。

## 十四、当前待办

- [ ] 阿里云短信凭证/签名/模板接入并验收
- [ ] 生产顾客端完整链路验收
- [ ] 荷官/管理端写入型验收
- [ ] OSS/COS 存储适配与迁移
- [ ] Prometheus/告警/外部可用性监控
- [ ] 首次正式恢复演练
- [ ] CI/CD 自动化发版
