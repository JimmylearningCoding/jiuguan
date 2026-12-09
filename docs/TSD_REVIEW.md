# TSD 专业细节评审（v1.0）

**结论**：整体达到可开工标准，评分约 **8.5/10**。M1 已把下面 1–5、10 项落到代码；剩余 6/7/9 项属于上线前工程化工作。

| # | 发现 | 风险 | M1 状态 |
| --- | --- | --- | --- |
| 1 | 超级管理员 Token 直接调用门店 API，绕过 `impersonate` 审计 | 高 | ✅ 平台 Token 访问 `/api/v1/**` 403；`impersonate` Token 带 `act`，访问 `/api/platform/**` 403 |
| 2 | `X-Store-Id` 只解析、未校验成员关系 | 高 | ✅ 普通员工校验 `id_membership`；平台代办校验 `act`；非法值 400；跨店 403 |
| 3 | MyBatis 租户拦截器无上下文返回 0 | 高 | ✅ 无上下文抛异常；查询必须显式租户上下文 |
| 4 | `*:*:*` 与 `@PreAuthorize` 不自动匹配 | 中 | ✅ `@perm` 支持 `*:*:*` / `battle:*` / `*:view`，并有单测 |
| 5 | Refresh Token 跨子域 Cookie | 中 | ✅ HttpOnly + SameSite=Lax + `withCredentials`；生产按域名配置 Secure |
| 6 | OpenAPI 目前是摘要 | 中 | ⏳ M2 前补全 P0 契约/契约测试 |
| 7 | 单机备份未纳入定时/恢复演练 | 中 | ⏳ 脚本已有；上线前加 cron + COS + 恢复演练 |
| 8 | `pf_store` 与 `tn_store` 重复 | 低 | 接受：平台读模型，写路径以 `tn_store` 为准 |
| 9 | `latest` 镜像 tag | 中 | ⏳ CI 必须用 git sha/语义版本 |
| 10 | 本地演示账号 | 低 | ✅ 已替换真实账号；local 仅保留演示种子/MFA bypass |

## M1 已落地

- Spring Boot 3.3 / Java 17：`mvn test`、`mvn package` 通过。
- Flyway V1 基线 + V2 协议/种子 + V3 租户码；M1 后 70 张表。
- 真实账号：`id_user` + BCrypt；平台 `pf_user` + TOTP；五角色 RBAC。
- JWT access + HttpOnly refresh + 旋转 + 登出 access 黑名单。
- `X-Store-Id` 成员校验、平台/门店 Token 双向隔离、`impersonate` + `pf_audit`。
- 协议签署幂等；登录/建店/员工/角色/审计。
- 前端四端最小壳；管理后台/平台端/荷官端登录后端实测通过。
- `server/scripts/m1_smoke.py`：**46 项断言全部 PASS**。

## M2 已落地

- 玩家/钱包/赠金/券卡/欠费/流水；商品/套餐/SKU/BOM；充值。
- 行锁 + 幂等 + 不能负；M2 29 项 + M1 46 项 = 75 项断言。
- 详见 `docs/M2_IMPLEMENTATION.md`。

## M3 已落地

- 模板/牌桌/建赛/报名/落座/开局/Rebuy/掉落/退赛/结算/作废/工时。
- 报名/Rebuy 扣券、名次奖励发券；动作幂等；已结算作废店长/老板确认。
- M1 46 + M2 29 + M3 36 = 111 项断言。
- 详见 `docs/M3_IMPLEMENTATION.md`。

## M4 已落地

- 订单/线下收款/退款/取消/顾客自提单/收款流水/日汇总。
- BALANCE/TICKET/CASH/DEBT/COMP；幂等、超退/未收款交付校验。
- M1 46 + M2 29 + M3 36 + M4 32 = **143 项断言**。
- 详见 `docs/M4_IMPLEMENTATION.md`。

## M5 已落地

- 平台看板、租户/门店、开店向导、套餐/订阅/账单、功能授权、模板、平台审计。
- 开店闭环 + 幂等；老板账号可登录；impersonate 进店可用。
- M1 46 + M2 29 + M3 36 + M4 32 + M5 26 = **169 项断言**。
- 详见 `docs/M5_IMPLEMENTATION.md`。

## M6 已落地

- 荷官 H5 5 Tab + 建赛 5 步 + 比赛详情桌位 + 订单/玩家/概况；PWA。
- `GET /api/v1/dealer/overview`、`/dealer/work-logs`。
- M1–M6 合计 **182 项断言**。
- 详见 `docs/M6_IMPLEMENTATION.md`。

## M7 已落地

- 顾客 H5 首页/荣誉榜/段位/服务/我的；比赛详情/查座；顾客自提单。
- 顾客专属 `/customer/home`、`/battles`、`/rank`、`/rankings`、`/profile` 等。
- M1–M7 合计 **202 项断言**。
- 详见 `docs/M7_IMPLEMENTATION.md`。

## M8 已落地

- 礼包定义/发放/核销（幂等）、顾客礼包、周月榜、段位权益。
- 财务对账/日结（`fn_daily_close`）、图片上传/静态访问。
- M1–M8 合计 **224 项断言**。
- 详见 `docs/M8_IMPLEMENTATION.md`。

## M9 已落地

- 管理后台礼包/财务/榜单/订单；实物库存扣减；段位权益自动发放；CSV 导出。
- SMS 适配器、顾客摄像头扫码/手动回退。
- M1–M9 合计 **238 项断言**。
- 详见 `docs/M9_IMPLEMENTATION.md`。

## 上线前必须补

1. 短信服务商、TOTP 绑定/恢复码；关闭 local bypass/回显。
2. 登录/短信限流；权限缓存；审计导出。
3. 完整 OpenAPI + 契约测试。
4. 备份 cron/恢复演练、监控告警、证书续期。
5. 产品基线 DDL 同步 M1 的 2 张协议表 + `tn_tenant.code`。
