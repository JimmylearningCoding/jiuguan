# M5 实施与验证报告：平台运营端

**版本**：v1.0  
**日期**：2026-12-09  
**范围**：平台看板、租户、门店、开店向导、套餐/订阅/账单、功能授权、模板中心、平台审计、impersonate。

## 一、结论

M5 已完成并通过 **26 项端到端断言**；M1–M5 合计 **169 项**。

- 后端 `mvn test` / `mvn package` 通过。
- Flyway V7 执行通过。
- 平台运营可完成“新租户 → 门店 → 老板账号 → 角色 → 套餐 → 授权 → 审计”的开店闭环。
- 新租户老板可直接登录门店后台；平台可 `impersonate` 进店。
- 平台前端新增运营看板/租户/门店/开店向导/套餐账单/授权/模板/审计页面。

## 二、数据库变更（V7__m5_platform.sql）

| 项 | 内容 |
| --- | --- |
| 幂等 | `pf_onboarding.idempotency_key` 唯一键 |
| 套餐 | 基础版/标准版/旗舰版；门店/员工上限、价格、功能 |
| 订阅 | 租户 1 标准版（演示） |
| 账单 | 租户 1 2026-12 待收 |
| 功能授权 | 门店 11 RANK/GIFT 开通；团购/在线支付关闭 |
| 模板 | ITEM/BATTLE/RANK/ROLE 四类平台模板 |
| 表数量 | 不新增表；仍为 70 张 |

## 三、API 清单

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/platform/v1/dashboard` | 租户/门店/营业/到期 |
| GET/POST | `/api/platform/v1/tenants` | 租户列表/创建 |
| PATCH | `/api/platform/v1/tenants/{id}/status` | 停用/恢复 |
| GET | `/api/platform/v1/stores` | 全平台门店 |
| PATCH | `/api/platform/v1/stores/{id}/status` | 营业/停业 |
| POST | `/api/platform/v1/stores/{id}/impersonate` | 进店（审计） |
| GET/POST/PATCH | `/api/platform/v1/plans` | 套餐 |
| GET/POST | `/api/platform/v1/subscriptions` | 订阅 |
| GET/POST | `/api/platform/v1/bills` | 平台账单 |
| POST | `/api/platform/v1/bills/{id}/pay` | 线下收款登记 |
| GET/POST | `/api/platform/v1/features` | 功能授权 |
| GET/POST/PATCH | `/api/platform/v1/templates` | 模板中心 |
| POST | `/api/platform/v1/onboarding/validate` | 开店校验 |
| POST | `/api/platform/v1/onboarding/commit` | 开店提交；需幂等键 |
| GET | `/api/platform/v1/onboarding` | 开店记录 |
| GET | `/api/platform/v1/audit` | 平台审计（分页） |

## 四、开店向导

```text
1 租户信息（code/name/联系人/套餐/到期）
2 门店信息（名称/地址/状态）
3 老板账号（username/password/name/phone）
4 角色模板（从模板店复制 OWNER/MANAGER/DEALER/CUSTOMER + 权限）
5 功能授权（RANK/GIFT/GROUP_BUY/ONLINE_PAY）
6 提交（幂等：租户 + 门店 + 老板 + 订阅 + 账单 + 授权 + 审计）
```

关键规则：

1. 租户码 `[a-z0-9-]{3,40}`，全局唯一。
2. 租户名称全局唯一；门店名租户内唯一。
3. 套餐必须启用；套餐门店上限校验。
4. 老板密码 BCrypt；账号写入 `id_user`，绑定 OWNER。
5. 角色从模板门店复制，权限一并复制。
6. 订阅 + 首期账单自动生成。
7. 开店提交幂等：重复提交返回同一租户/门店。
8. 平台审计记录 `ONBOARDING_COMMIT`。
9. 平台 Token 仍不能直接调门店 API；进店必须 `impersonate`。

## 五、验证

```bash
cd server
mvn test
mvn -DskipTests package
BASE_URL=http://127.0.0.1:8080 python3 scripts/m1_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m2_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m3_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m4_smoke.py
BASE_URL=http://127.0.0.1:8080 python3 scripts/m5_smoke.py
```

| 套件 | 结果 |
| --- | --- |
| M1 | 46/46 |
| M2 | 29/29 |
| M3 | 36/36 |
| M4 | 32/32 |
| M5 | 26/26 |
| 合计 | **169** |

M5 覆盖：平台 MFA 登录、看板、套餐/模板列表、开店校验（非法租户码）、开店提交、幂等提交、老板登录、门店/成员、平台门店列表、功能授权、账单收款、订阅、模板新建/更新、impersonate 进店、impersonated 平台接口 403、租户停用后登录 401、平台审计。

## 六、平台前端

新增 `M5View.vue`：

- 运营看板：租户/门店/营业/到期；
- 租户/门店列表与停用/营业操作；
- 开店向导表单 + 校验 + 提交；
- 套餐/账单；
- 功能授权；
- 模板中心；
- 平台审计。

浏览器已验证平台登录、看板数据、开店向导页面渲染。

## 七、已知边界

| 项 | 说明 |
| --- | --- |
| 模板应用 | 开店记录保存 templateIds；商品/比赛模板复制到新店在 M6/开店后任务执行 |
| 套餐编辑 UI | 后端 CRUD 完成；平台页面目前只读列表，编辑表单后续补 |
| 租户续费 | 订阅创建 + 账单；自动续费/到期提醒在 M8 |
| 账单支付 | 线下登记；在线支付后续接 |
| 平台审计 | 分页列表；导出/筛选在 M8 |
| 删除租户 | 仅停用，不物理删除；数据保留 |
| 门店上限校验 | 开店校验；平台手工建店/租户换套餐时需补 |

## 八、下一步

M6：荷官端 H5 完整 6 Tab + 建赛 5 步 + 比赛详情/订单/玩家/礼包/概况/工时；同时补 M3/M4 后台页面。
