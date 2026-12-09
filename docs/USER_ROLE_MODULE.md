# 用户列表与角色列表复刻记录

**对照**：`https://manager.somtop.tv/system/users`、`/system/roles`（只读查看）  
**目标**：后台/荷官端共用账号、门店角色、状态、登录信息和权限配置。

## 一、用户列表

```text
用户名 / 昵称搜索
导出 CSV
新增用户

ID / 用户名 / 昵称 / 角色 / 状态 /
登录 IP / 登录时间 / 操作

操作
  编辑
  重置密码
  移出门店
```

新增/编辑：

```text
用户名
昵称
密码（新增时）
角色
```

状态支持启用/停用。

## 二、角色列表

```text
管理后台 / 荷官端 两个 Tab
新增角色

角色名称 / 终端 / 权限数量 / 状态 / 操作
```

角色编辑：

```text
角色名称
状态
权限分组勾选
```

内置角色不允许删除；OWNER 不允许改权限。

## 三、后端接口

用户：

```text
GET    /api/v1/users
POST   /api/v1/users
PATCH  /api/v1/users/{id}
PATCH  /api/v1/users/{id}/status
POST   /api/v1/users/{id}/reset-password
DELETE /api/v1/users/{id}/membership
```

角色：

```text
GET    /api/v1/roles
POST   /api/v1/roles
PATCH  /api/v1/roles/{id}
PATCH  /api/v1/roles/{id}/status
DELETE /api/v1/roles/{id}
GET    /api/v1/permissions
PUT    /api/v1/roles/{id}/permissions
```

## 四、表模型

不需要新增表，复用：

```text
id_user              账号
id_membership        员工-门店-角色
id_role              角色
id_role_permission   角色权限
id_permission        权限定义
```

用户列表的登录 IP / 登录时间来自：

```text
id_user.last_login_ip
id_user.last_login_at
```

移出门店使用 `id_membership` 软删除，不物理删除账号。

## 五、验证

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/user_role_smoke.py
```

14 项 PASS：

- 登录
- 用户列表
- 用户字段（角色/登录 IP/登录时间/门店关系）
- 角色列表
- 角色字段
- 新增用户
- 新用户可见
- 用户状态
- 重置密码
- 新增角色
- 角色权限
- 更新角色
- 删除角色
- 移出门店

全量 **379 PASS**。

## 六、差异

| 项 | 当前 |
| --- | --- |
| 用户/角色 CRUD | 已完成 |
| 登录 IP/登录时间 | 已完成 |
| 移出门店 | 已完成 |
| 角色权限分组 | 已完成 |
| 多角色同时分配 | 当前门店关系一人一角色；表结构支持多行，后续可扩展 |
| 密码复杂度 | 前端展示并要求，后端保留兼容策略 |
| 用户登录审计 | 登录时更新 last_login_ip/at |
