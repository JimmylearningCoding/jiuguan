# M1 实施与验证报告：账号 / 租户门店 / 五角色 / 审计

**版本**：v1.0  
**日期**：2026-12-09  
**范围**：真实账号体系、JWT/Refresh、五角色、租户/门店成员、协议、审计、平台超级管理员、`impersonate`、顾客短信登录、门店/员工/角色管理。

## 一、结论

M1 已完成并通过 **46 项端到端断言**：

- 后端 `mvn test` / `mvn package` 通过（Java 17）。
- Flyway V1（68 表）+ V2（协议/种子）+ V3（租户码）执行通过。
- 管理后台、平台端、荷官端构建通过；管理后台/平台端/荷官端登录后端实测通过。
- 权限边界、跨店访问、平台/门店 Token 隔离、access/refresh 撤销、`impersonate` 审计均验证。

## 二、数据库变更

### V2__m1_identity.sql

| 变更 | 说明 |
| --- | --- |
| `id_agreement` | 员工协议（租户级、版本、正文、状态、发布时间） |
| `id_agreement_sign` | 协议签署（用户/协议/IP/UA；唯一键幂等） |
| 种子数据 | 租户 `听花酒馆`（code `somtop`）、门店 11、四个角色、25 个权限点 |
| 员工 | `admin/admin123`（OWNER）、`manager/manager123`（MANAGER）、`dealer/dealer123`（DEALER） |
| 平台 | `platform/platform123`，`SUPER_ADMIN`，TOTP secret（本地可用 123456） |
| 顾客 | `13800000000`（M1 仅账号，玩家档案在 M2） |

### V3__tenant_code.sql

- `tn_tenant.code` 唯一登录码；`somtop` 为演示租户码。
- 登录不再依赖可变的租户名称。

> 说明：产品基线 DDL v1.0 为 68 表；M1 迁移新增 2 张协议表并给 `tn_tenant` 增加 `code`。后续文档同步时把基线 DDL 升级为 70 表。

## 三、账号与权限

| 角色 | 账号 | 密码 | 关键权限 |
| --- | --- | --- | --- |
| 老板 OWNER | `admin` | `admin123` | 全部 25 项（门店创建、角色、审计、财务等） |
| 店长 MANAGER | `manager` | `manager123` | 除建店/改角色/导出外的门店经营权限 |
| 荷官 DEALER | `dealer` | `dealer123` | 比赛/订单/玩家资产/收款查看；无系统权限 |
| 平台超级管理员 | `platform` | `platform123` + MFA `123456`（local） | `*:*:*`；租户/门店/进店审计 |

登录请求：

```json
{
  "tenantCode": "somtop",
  "username": "admin",
  "password": "admin123",
  "storeId": 11,
  "terminal": "admin"
}
```

荷官端传 `"terminal":"dealer"`；平台端走 `/api/platform/v1/auth/login`，额外传 `mfaCode`。

## 四、接口清单（M1）

### 员工/顾客认证

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/auth/login` | 员工登录；返回 access + HttpOnly refresh Cookie |
| POST | `/api/v1/auth/refresh` | 旋转 Refresh；旧 Token 立即失效 |
| POST | `/api/v1/auth/logout` | 撤销 Refresh + access 黑名单 |
| GET | `/api/v1/auth/me` | 用户/租户/门店/权限/协议 |
| GET | `/api/v1/auth/agreement` | 最新协议 |
| POST | `/api/v1/auth/agreement/accept` | 签署（幂等） |
| POST | `/api/v1/customer/auth/sms` | 顾客验证码（local 返回 debugCode） |
| POST | `/api/v1/customer/auth/login` | 顾客登录 |
| GET | `/api/v1/customer/me` | 顾客本人 |

### 租户/门店/员工/角色/审计

| 方法 | 路径 | 权限 |
| --- | --- | --- |
| GET | `/api/v1/stores` | `store:view` |
| POST | `/api/v1/stores` | `store:create` |
| PATCH | `/api/v1/stores/{id}` | `store:update` |
| PATCH | `/api/v1/stores/{id}/status` | `store:status` |
| GET | `/api/v1/users` | `user:view` |
| POST | `/api/v1/users` | `user:create` |
| PATCH | `/api/v1/users/{id}` | `user:update` |
| PATCH | `/api/v1/users/{id}/status` | `user:status` |
| POST | `/api/v1/users/{id}/reset-password` | `user:reset-password` |
| GET | `/api/v1/roles` / `/permissions` | `role:view` |
| PUT | `/api/v1/roles/{id}/permissions` | `role:update`（OWNER 不可改） |
| GET | `/api/v1/audit-logs` | `audit:view` |
| GET | `/api/v1/system/ping` | `system:ping` |

### 平台

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/platform/v1/auth/login` | 密码 + MFA；audience `platform` |
| POST | `/api/platform/v1/auth/refresh` | 平台 Refresh |
| POST | `/api/platform/v1/auth/logout` | 平台退出 |
| GET | `/api/platform/v1/auth/me` | 平台账号 |
| GET | `/api/platform/v1/tenants` | 租户列表 |
| GET | `/api/platform/v1/stores` | 全平台门店 |
| POST | `/api/platform/v1/stores/{id}/impersonate` | 换 15 分钟门店 Token；写 `pf_audit` |
| GET | `/api/platform/v1/audit` | 平台审计 |

## 五、安全不变量（已实现）

1. **平台 Token 不能直接访问门店 API**：`TenantContextFilter` 拦截，返回 403。
2. **门店 Token 不能访问平台 API**：同样拦截；`impersonate` Token 的 `*:*:*` 不能越界到平台。
3. **`X-Store-Id` 必须属于当前用户**：普通员工查 `id_membership`；平台代办必须有 `act` claim；非法值 400/403。
4. **顾客不能切店**：`X-Store-Id` 必须等于 Token 的 `sid`。
5. **无租户上下文拒绝查询业务表**：MyBatis 租户拦截器抛异常，不再返回 `0`。
6. **通配权限**：`*:*:*`、`battle:*`、`*:view` 统一由 `@perm` 判断。
7. **Access 撤销**：登出写 Redis `auth:blacklist:{jti}`；旧 access 立即 401。
8. **Refresh 旋转**：每次刷新删除旧 key；重复使用返回 401。
9. **OWNER 权限保护**：内置 OWNER 角色不允许通过接口改权限。
10. **协议幂等**：重复签署不报错；`me` 返回 `agreementSigned`。

## 六、验证

### 自动化

```bash
cd server
mvn test
mvn -DskipTests package
BASE_URL=http://127.0.0.1:8080 python3 scripts/m1_smoke.py
```

**结果**：`mvn test` 通过（ArchUnit + TOTP/权限单测）；`m1_smoke.py` **46 项全部 PASS**。

### 浏览器

| 端 | 账号 | 结果 |
| --- | --- | --- |
| 管理后台 | `admin/admin123`，租户码 `somtop` | 登录成功；显示真实用户/租户/门店/25 权限 |
| 平台端 | `platform/platform123` | 登录成功；显示 SUPER_ADMIN |
| 荷官端 | `dealer/dealer123` | 登录成功；audience=dealer |
| 顾客端 | 静态壳 | M1 仅账号接口，页面在 M7 接入 |

## 七、已知边界

| 项 | 说明 |
| --- | --- |
| 短信 | local 固定 `123456` 并回显；生产接短信服务商，关闭回显 |
| TOTP | 已实现 HMAC-SHA1；local 允许 `123456`；生产提供绑定/二维码 |
| 限流 | 登录/短信限流尚未接入；M1 之后补 Redis 计数器 |
| 审计导出 | 仅列表；导出在财务/合规阶段 |
| 权限缓存 | 每请求查角色权限；上量后加 Redis 缓存 |
| 产品 DDL 同步 | M1 迁移新增 2 表 + tenant code；基线 DDL 文档待同步 |
| 业务模块 | 玩家/资产/比赛/订单仍是包骨架，M2 起实现 |

## 八、下一步

进入 M2：玩家档案 + 钱包/赠金/券卡/欠费/流水 + 商品/套餐/酒卡；随后 M3 比赛。
