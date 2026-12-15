# 云生产各角色验收与操作试验

**环境**：阿里云 ECS `8.148.195.31`（`ssh shangshui`）  
**生产分支**：`prod/aliyun`  
**记录日期**：2026-12-14  
**生产域名**：

```text
管理后台   https://manager.shangshui.online/
荷官端     https://dlr.shangshui.online/
顾客端     https://huc.shangshui.online/
平台运营端 https://platform.shangshui.online/
```

配套文档：

- 生产部署说明：[deploy/prod/README.md](../deploy/prod/README.md)
- 生产运维手册：[PRODUCTION_OPERATIONS.md](PRODUCTION_OPERATIONS.md)

> 本文档只记录角色、入口、操作步骤和验收结果，不记录密码、JWT、数据库密码、短信密钥或平台 MFA secret。生产凭据在 ECS 的 `/home/admin/somtop-prod-credentials.txt`（`600`）。

## 一、生产账号与角色

生产库：`somtop_prod`，租户代码：`somtop`，门店：`11`。

| 角色 | 终端 | 生产账号 | 入口 | 状态 |
|---|---|---|---|---|
| 老板 OWNER | ADMIN | `somtop_owner` | manager 域名 | 正常 |
| 店长 MANAGER | ADMIN | `somtop_manager` | manager 域名 | 正常 |
| 荷官 DEALER | DEALER | `somtop_dealer` | dlr 域名 | 正常 |
| 平台超级管理员 | PLATFORM | `somtop_platform` | platform 域名 | 正常，密码登录（MFA 当前暂时关闭） |
| 租户超级管理员 | ADMIN | `somtop_superadmin` | manager 域名 | 正常，直登管理后台；SUPER_ADMIN / `*:*:*` |
| 顾客 CUSTOMER | CUSTOMER | 注册产生 | huc 域名 | 页面正常；真实短信登录已开通 |

演示账号 `admin`、`manager`、`dealer`、`hzmm` 已置为停用；旧 `admin/admin123` 实测返回 `401 账号或密码错误`。

角色权限数量（生产库实际值）：

```text
OWNER   49 项
MANAGER 44 项
DEALER  27 项
```

主要差异：

- OWNER 额外拥有 `dealer:switch-store`、`store:create`、`report:export`、`system:ping`、`role:update` 等能力。
- MANAGER 可以管理员工、比赛、订单、礼包、财务，但不能创建门店，也不能切换荷官门店。
- DEALER 只能进入荷官终端相关操作，重点是比赛、桌位、玩家、酒水、礼包核销和工时。
- 平台账号不绑定门店，使用独立平台账号体系；当前 MFA 暂时关闭；不能拿 admin 端账号代替。

## 二、本次已经实际验证的项目

### 2.1 HTTPS 与静态页面

在 2026-12-14 生产环境实测：

| 项目 | 结果 |
|---|---|
| manager 首页 | `200` |
| dlr 首页 | `200` |
| huc 首页 | `200` |
| platform 首页 | `200` |
| 四端主 JS 资源 | 均 `200` |
| `shangshui.online` | `301` 到 manager |

### 2.2 登录

| 账号 | 入口 | 结果 |
|---|---|---|
| `somtop_owner` | manager `/api/v1/auth/login` | `200 ok` |
| `somtop_manager` | manager `/api/v1/auth/login` | `200 ok` |
| `somtop_dealer` | manager `/api/v1/auth/login` | `200 ok` |
| `somtop_platform` | platform `/api/platform/v1/auth/login` | `200 ok`（当前无需 MFA） |
| 旧 `admin/admin123` | manager | `401`，已停用 |
| 生产登录 Cookie | HTTPS 响应 | `Secure; HttpOnly; SameSite=Lax` |

### 2.3 生产数据与基础设施

```text
Flyway: V37
customers: 0
players:   0
orders:    0
```

说明：生产库保留了门店、角色、权限、房间 1–4、商品/套餐、基础比赛模板，并创建了 `MTT 标准赛` 生产模板；演示顾客、订单、比赛和资产数据已清理。

已实测：

- 后端 `http://127.0.0.1:8080/actuator/health`：`UP`
- 上传目录 `/uploads/...`：通过 huc 域名访问 `200`
- 每日备份：数据库、上传目录、配置均成功生成
- 旧 `yshop-candidate`、旧 Nginx：`inactive + disabled`
- 旧 18443 端口：防火墙已关闭

### 2.4 尚未完成/不能标记为通过的验收

| 项目 | 状态 | 原因 |
|---|---|---|
| 顾客真实手机号登录 | 通过（内部测试号） | 已切换 `SMS_PROVIDER=aliyun`；真实验证码登录成功，旧测试码 123456 返回 401 |
| 顾客扫码、报名、游戏卡消费全链路 | 待完整验收 | 真实短信登录已可用；仍需顾客注册、预约、报名、游戏卡消费全链路验收 |
| 荷官端写入型比赛/订单测试 | NOT TESTED | 生产库当前无业务数据，避免制造脏数据；按本文手工验收清单在受控时段执行 |
| 平台开店/授权/账单写入 | NOT TESTED | 高风险管理操作，需业务确认后执行 |
| 生产对象存储 OSS | LOCAL | 当前使用 `/opt/somtop/uploads`，OSS 适配器未启用 |

> “未测试”不等于功能失败；云生产环境不能直接运行本地 smoke，因为 smoke 会写入大量演示数据。

## 三、通用登录方式

### 3.1 管理后台 / 荷官端

1. 打开 `https://manager.shangshui.online/` 或 `https://dlr.shangshui.online/`。
2. 租户代码填 `somtop`。
3. 用户名和密码从 ECS 凭据文件读取：

```bash
ssh shangshui
cat ~/somtop-prod-credentials.txt
```

4. 登录后确认右上角显示的角色与预期一致。
5. 退出后确认刷新令牌 Cookie 被清除。

### 3.2 平台运营端

1. 打开 `https://platform.shangshui.online/`。
2. 使用 `somtop_platform` 和凭据文件中的密码。
3. 当前 MFA 暂时关闭，不需要 TOTP；后续恢复时再导入凭据文件里的 `otpauth://` URI。
4. 平台端不使用租户代码；它是独立平台账号体系。

### 3.3 顾客端

当前页面可打开，真实短信验证码登录已开通，临时测试码 123456 已关闭。按第六节使用真实短信验收。

## 四、OWNER（老板）验收清单

入口：`https://manager.shangshui.online/`

| # | 操作 | 预期 | 结果 |
|---|---|---|---|
| O1 | 使用 `somtop_owner` 登录 | 进入运营总览，角色显示老板 | 已验证登录 |
| O2 | 刷新页面 | 会话保持，不重复登录 | 待手工点击 |
| O3 | 运营总览 | 今日实收、订单、比赛等指标可加载 | 待手工点击 |
| O4 | 玩家列表 | 可查询/新增/编辑玩家；可做资产调整；可查看/重置顾客登录密码 | 已验证密码状态/重置 |
| O5 | 比赛配置 | 可见模板列表，可创建/编辑比赛模板 | 待手工点击 |
| O6 | 比赛记录 | 可建赛、报名、落座、结算、作废 | 待受控写入 |
| O7 | 座位管理 | 可查看牌桌与座位码 | 待手工点击 |
| O8 | 礼包管理 | 可创建礼包、发放、查看核销 | 待手工点击 |
| O9 | 订单/收款/财务 | 可查看订单、收款记录、财务对账；新订单右上角提醒与吧台订单自动刷新 | 已用测试订单验证提醒/刷新 |
| O10 | 用户列表 | 可创建员工、分配角色、重置密码、停用 | 待手工点击 |
| O11 | 角色列表 | 可查看权限；OWNER 可调整角色权限 | 待谨慎点击 |
| O12 | 报表导出 | 可导出 CSV/Excel | 待手工点击 |

注意事项：

- O5 创建模板、O6 建赛、O8 发礼包、O10 创建员工都属于写入操作。生产验收应使用明确的测试名称，并在验收后按流程清理或保留审计。
- 不要使用 `admin/admin123`；旧账号已被停用。
- 生产 MTT 模板名称为 `MTT 标准赛`，可查看其 `MULTI + MTT` 配置后再建赛。

## 五、MANAGER（店长）验收清单

入口：`https://manager.shangshui.online/`

| # | 操作 | 预期 | 结果 |
|---|---|---|---|
| M1 | 使用 `somtop_manager` 登录 | 进入管理后台，角色显示店长 | 已验证登录 |
| M2 | 运营总览 | 可查看本店数据 | 待手工点击 |
| M3 | 玩家/资产 | 可新增玩家、调整资产、查看流水 | 待手工点击 |
| M4 | 比赛配置/比赛记录 | 可创建和管理比赛、结算 | 待受控写入 |
| M5 | 座位管理 | 可查看桌位和座位码 | 待手工点击 |
| M6 | 订单/吧台订单 | 可创建、交付、退款；新订单右上角提醒与吧台订单自动刷新 | 已用测试订单验证提醒/刷新 |
| M7 | 礼包/段位 | 可创建、发放、核销礼包 | 待手工点击 |
| M8 | 用户列表 | 可创建员工、分配角色、重置密码 | 待手工点击 |
| M9 | 门店设置 | 可修改当前门店资料 | 待手工点击 |
| M10 | 越权检查 | 不应出现创建门店/切换荷官门店入口 | 待手工确认 |

重点权限差异：MANAGER 没有 `store:create` 和 `dealer:switch-store`，不应在管理端看到“创建门店”或跨店切换能力。

## 六、DEALER（荷官）验收清单

入口：`https://dlr.shangshui.online/`

荷官端是手机 H5，建议用真机或手机尺寸浏览器验收。

| # | 操作 | 预期 | 结果 |
|---|---|---|---|
| D1 | 使用 `somtop_dealer` 登录 | 进入荷官工作台 | 已验证登录 |
| D2 | 概况 | 显示当前门店、比赛、订单等状态 | 待手工点击 |
| D3 | 比赛列表 | 可选择进行中/待开始比赛 | 待手工点击 |
| D4 | 桌位/玩家 | 可认领桌位、查看座位、确认落座 | 待受控操作 |
| D5 | 开局条件 | 少于 2 人落座时拒绝开局 | 待受控操作 |
| D6 | 玩家掉落 | 必须确认原桌；成功后空 MTT 桌自动关闭 | 待受控操作 |
| D7 | 玩家退赛 | 未结算时按规则退款/处理游戏卡 | 待受控操作 |
| D8 | MTT 迁座 | 生成迁座计划、扫码/移座、来源桌关闭 | 待受控操作 |
| D9 | 酒水订单 | 可创建、交付、退款吧台订单 | 待受控写入 |
| D10 | 礼包核销 | 输入核销码成功/重复核销提示明确 | 待受控写入 |
| D11 | 工时 | 可查看/记录工时 | 待手工点击 |
| D12 | 越权检查 | 不能进入员工管理、角色管理、财务设置 | 待手工确认 |

生产写入建议：

- 使用真实门店营业前的受控时段。
- 使用明确的测试玩家/测试订单，不要用真实顾客手机号。
- 全部写入操作应能通过审计日志追溯。
- 当前生产无真实顾客和业务订单，写入测试后要评估是否保留为正式业务数据。

## 七、CUSTOMER（顾客）验收清单

入口：`https://huc.shangshui.online/`

当前状态：页面和静态资源正常；真实短信已开通；已支持验证码登录和密码登录；临时测试码 `123456` 已关闭。

真实短信方式：

```text
打开 huc.shangshui.online
→ 选择「验证码登录」或「密码登录」
→ 验证码登录：输入手机号 → 获取并输入真实短信验证码
→ 首次登录：填写昵称并设置登录密码
→ 后续：手机号+密码登录，或继续验证码登录
```

正式短信验收：

| # | 操作 | 预期 |
|---|---|---|
| C1 | 输入手机号获取验证码 | 收到真实短信，响应不返回 debugCode |
| C2 | 验证码登录/注册 | 新顾客生成 `id_customer`，并可完成注册资料（昵称+登录密码） |
| C3 | 选择门店 | 只能访问租户内已启用门店 |
| C4 | 首页/公告/榜单 | 只显示当前门店数据 |
| C5 | 比赛列表 | 显示未来可报名场次 |
| C6 | 预约座位 | 同店、未开始、座位未被占用时成功 |
| C7 | 游戏卡报名 | 游戏卡不足时提示明确；成功时只扣一张 |
| C8 | 扫码回原座 | 同一顾客重复扫码不产生第二条记录 |
| C9 | 我的礼包/订单 | 只显示自己的数据 |
| C10 | 弱网/刷新 | 不重复扣卡、不重复报名 |
| C11 | 密码登录 | 注册后可用手机号+密码登录；错误密码提示；连续错误限流 |
| C12 | 历史顾客设置密码 | 验证码登录 → 我的 → 设置登录密码后可密码登录 |
| C13 | 后台重置密码 | OWNER/MANAGER 在玩家编辑中可重置；新密码可登录、旧密码失败 |

安全要求：

- 生产必须关闭 `debugCode`，短信接口不能回显验证码。
- 当前日志短信 sender 只记录脱敏手机号，不打印验证码；因此不能用日志代替真实短信验收。

## 八、PLATFORM（平台运营）验收清单

入口：`https://platform.shangshui.online/`

| # | 操作 | 预期 | 结果 |
|---|---|---|---|
| P1 | `somtop_platform` 密码登录 | 进入平台看板 | 已验证登录（当前无 MFA） |
| P2 | 租户列表 | 可查看租户状态、有效期 | 待手工点击 |
| P3 | 门店列表 | 可查看门店、授权功能 | 待手工点击 |
| P4 | 套餐/订阅/账单 | 可查看套餐、订阅、账单 | 待手工点击 |
| P5 | 开店向导 | 创建租户/门店/老板账号需要业务确认 | 未执行 |
| P6 | 功能授权 | 门店功能开启/关闭需要业务确认 | 未执行 |
| P7 | 平台审计 | 查看平台操作审计 | 待手工点击 |
| P8 | MFA 当前关闭 | 不填 TOTP 可正常登录；后续恢复时再验证 TOTP | 已验证 |

平台账号权限高，生产写操作必须由业务负责人确认后再执行；平台 MFA 当前暂时关闭，MFA secret 仍只保存在 ECS 凭据文件中，后续恢复时使用。

## 九、验收证据与复验命令

以下命令不包含密码；密码从 ECS 凭据文件读取或在服务器上执行。

### 9.1 健康检查

```bash
ssh shangshui
curl -s http://127.0.0.1:8080/actuator/health
sudo systemctl is-active somtop caddy
```

### 9.2 公网页面检查

```bash
for h in manager dlr huc platform; do
  curl -sS -o /dev/null -w "$h %{http_code}\n" https://$h.shangshui.online/
done
```

### 9.3 证书检查

```bash
sudo journalctl -u caddy -n 100 | grep -E "certificate obtained|error"
```

### 9.4 角色数据检查

```bash
sudo mysql -N -e "
SELECT u.username, r.role_key, m.status
FROM somtop_prod.id_user u
JOIN somtop_prod.id_membership m ON m.user_id = u.id
JOIN somtop_prod.id_role r ON r.id = m.role_id
WHERE m.status = 1
ORDER BY u.id;"
```

### 9.5 旧账号停用检查

```bash
sudo mysql -N -e "
SELECT username, status FROM somtop_prod.id_user
WHERE username IN ('admin','manager','dealer','hzmm');"
```

预期全部 `status=0`。

## 十、验收结论

| 范围 | 结论 |
|---|---|
| 云服务器/HTTPS/四端部署 | 通过 |
| 生产账号/角色/旧账号隔离 | 通过 |
| 管理后台登录（OWNER/MANAGER/DEALER） | 通过 |
| 平台登录（MFA 当前关闭） | 通过 |
| 顾客端页面 | 通过 |
| 顾客真实短信/完整业务链路 | 真实短信已通过；密码注册/登录与后台重置已验证；完整业务链路待验收 |
| 荷官/平台写入型业务 | 未执行，需业务确认 |

下一步优先级：

1. 提供阿里云短信 AccessKey、签名和模板，完成顾客端真实登录与报名验收。
2. 在受控时段执行一次荷官/管理端写入型验收，保留测试标识和审计记录。
3. 接入 OSS/COS 和监控告警，完成 M10 剩余生产项。
