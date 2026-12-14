# SOMTOP 阿里云生产部署（prod/aliyun 分支）

该分支只承载阿里云生产环境的部署配置，不改变 `main` 本地开发分支。

配套文档：

- [云生产使用手册](../../docs/ONLINE_USER_GUIDE.md)
- [阿里云短信接入指南](../../docs/SMS_ACTIVATION.md)
- [生产后续工作路线图](../../docs/PRODUCTION_ROADMAP.md)
- [各角色验收与试验](../../docs/PRODUCTION_ROLE_ACCEPTANCE.md)
- [生产运维与操作手册](../../docs/PRODUCTION_OPERATIONS.md)

## 一、生产拓扑

```text
Internet
  ├── https://manager.shangshui.online  -> /opt/somtop/web/manager
  ├── https://dlr.shangshui.online      -> /opt/somtop/web/dealer
  ├── https://huc.shangshui.online      -> /opt/somtop/web/customer
  ├── https://platform.shangshui.online -> /opt/somtop/web/platform
  └── /api/* -> 127.0.0.1:8080
                  │
                  ├── MySQL 8 / somtop_prod / somtop_app
                  ├── Redis 7 / requirepass
                  └── /opt/somtop/uploads（本地持久目录）
```

Caddy 负责 HTTPS 自动证书、静态文件和 `/api` 反向代理；后端由 systemd 管理。旧的 `yshop-candidate`、旧的 Nginx 18443 站点不再使用，停止并保留文件/DNS 回滚点，不删除原数据库。

## 二、DNS 前置条件

在域名 DNS 中配置以下 A 记录，TTL 600：

```text
manager.shangshui.online   A   8.148.195.31
dlr.shangshui.online       A   8.148.195.31
huc.shangshui.online       A   8.148.195.31
platform.shangshui.online  A   8.148.195.31
```

Caddy 需要这些记录生效后才能签发 HTTPS 证书。未生效前只能通过服务器内网 `127.0.0.1` 验证 API。

## 三、首次部署

### 1. 服务器准备

```bash
ssh shangshui
sudo systemctl disable --now yshop-candidate nginx
sudo cp /etc/caddy/Caddyfile /etc/caddy/Caddyfile.old-yshop
sudo cp /opt/yshop ... # 不删除原服务，只停用
sudo mkdir -p /opt/somtop/{server,web/{manager,platform,dealer,customer},uploads,backups}
sudo useradd --system --home /opt/somtop --shell /usr/sbin/nologin somtop
sudo chown -R somtop:somtop /opt/somtop
```

MySQL/Redis 使用系统服务。创建独立生产库与账号：

```bash
sudo mysql <<'SQL'
CREATE DATABASE IF NOT EXISTS somtop_prod CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'somtop_app'@'127.0.0.1' IDENTIFIED BY 'REPLACE_DB_PASSWORD';
ALTER USER 'somtop_app'@'127.0.0.1' IDENTIFIED BY 'REPLACE_DB_PASSWORD';
GRANT ALL PRIVILEGES ON somtop_prod.* TO 'somtop_app'@'127.0.0.1';
FLUSH PRIVILEGES;
SQL
```

Redis 建议启用密码并只监听循环地址：

```bash
sudo sed -i 's/^# requirepass .*/requirepass REPLACE_REDIS_PASSWORD/' /etc/redis/redis.conf
sudo systemctl restart redis-server
```

### 2. 构建并上传

在本地生产分支执行：

```bash
cd /Users/heziming/jiuguan_java/server
mvn -q -DskipTests package

cd ../web
for app in admin platform dealer customer; do npm run build:$app; done

# 示例；实际文件由部署脚本/运维执行 scp/rsync
rsync -av server/target/somtop-server-0.1.0-SNAPSHOT.jar shangshui:/opt/somtop/server/somtop-server.jar
rsync -av web/apps/admin/dist/      shangshui:/opt/somtop/web/manager/
rsync -av web/apps/platform/dist/   shangshui:/opt/somtop/web/platform/
rsync -av web/apps/dealer/dist/     shangshui:/opt/somtop/web/dealer/
rsync -av web/apps/customer/dist/   shangshui:/opt/somtop/web/customer/
```

### 3. 环境文件与 systemd

```bash
sudo mkdir -p /etc/somtop
sudo install -o root -g root -m 600 deploy/prod/somtop.env.example /etc/somtop/somtop.env
sudo vi /etc/somtop/somtop.env  # 替换所有密码、JWT、域名和短信配置
sudo install -m 644 deploy/prod/somtop.service /etc/systemd/system/somtop.service
sudo systemctl daemon-reload
sudo systemctl enable --now somtop
```

首次启动会执行 Flyway V1–V37。数据库初始化完成后再执行业务数据清理和账号初始化：

```bash
# 只在确认目标为 somtop_prod 的新库时执行；脚本会禁用演示账号并清理演示业务数据。
sudo CONFIRM=YES DB_NAME=somtop_prod bash deploy/prod/init-production.sh
```

脚本生成的生产账号与密码应保存在服务器 `/root/somtop-prod-credentials.txt`（root 0600），不要提交到仓库。

### 4. Caddy

```bash
sudo install -m 644 deploy/prod/Caddyfile /etc/caddy/Caddyfile
sudo caddy validate --config /etc/caddy/Caddyfile
sudo systemctl reload caddy
```

DNS 生效后检查：

```bash
curl -I https://manager.shangshui.online/
ssh shangshui 'curl -s http://127.0.0.1:8080/actuator/health'
```

### 5. 数据备份

```bash
sudo install -m 755 deploy/prod/backup.sh /usr/local/sbin/somtop-backup
sudo crontab -e
# 03:20 每日备份
20 3 * * * /usr/local/sbin/somtop-backup >>/var/log/somtop-backup.log 2>&1
```

## 四、生产账号原则

- 演示账号 `admin / manager / dealer / hzmm` 和平台演示账号必须停用。
- 生产老板、店长、荷官使用新账号并分别绑定 `OWNER`、`MANAGER`、`DEALER`。
- 平台账号使用独立密码和 TOTP，禁止使用 `123456` 本地绕过。
- 不在仓库保存真实密码、JWT、数据库密码、短信密钥、TOTP secret。

## 五、当前生产限制

- `SMS_PROVIDER=log` 时只记录脱敏日志，不发送真实短信；顾客登录暂不可用于真实顾客。拿到阿里云短信密钥、签名、模板后改为 `SMS_PROVIDER=aliyun` 并重启后端。
- 图片存储先使用 `/opt/somtop/uploads`，保留 OSS 接入配置模板；未来接入 OSS 时替换存储适配器并迁移历史 `/uploads`。
- 单机部署；数据库和上传目录需要每日备份，旧数据库和旧服务文件先保留，确认后再清理。

## 六、回滚

```bash
# 新服务回滚：恢复上一个 jar 和静态目录后重启 systemd
sudo systemctl stop somtop
sudo cp /opt/somtop/releases/<previous>/server.jar /opt/somtop/server/somtop-server.jar
sudo systemctl start somtop

# 旧服务紧急恢复（不删除配置前）：
sudo systemctl enable --now yshop-candidate nginx
sudo install -m 644 /etc/caddy/Caddyfile.old-yshop /etc/caddy/Caddyfile
sudo systemctl reload caddy
```
