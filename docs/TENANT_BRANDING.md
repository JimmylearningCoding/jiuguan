# 多租户品牌文案配置

**日期**：2026-12-27  
**分支**：`prod/aliyun`

## 背景

此前 H5 登录页、管理后台和荷官端登录页中的 STARRIVER / 星河酒馆品牌文字是全局硬编码，不能按租户切换。新增租户「博德酒馆」后，需要这些文字跟随租户显示。

## 数据模型

`tn_tenant` 新增字段：

```text
brand_name VARCHAR(80) NULL COMMENT '品牌展示名'
```

读取规则：

```text
brandName = tenant.brand_name
如果为空/空白 → 回退 tenant.name
```

当前值：

```text
租户 1 (starriver)：brand_name = STARRIVER
租户 2 (bode)：brand_name = 博德酒馆
```

初始化迁移：`V49__tenant_brand_name.sql`。

图片、Logo 和页面的整体视觉仍沿用 STAR RIVER 全局资源，本次只做文字品牌配置。

## 后台配置

平台运营端租户列表显示租户品牌名，并新增「品牌」按钮，可修改品牌展示文案。

接口：

```text
PATCH /api/platform/v1/tenants/{id}/branding
X 需要 platform:tenant:update 权限
Body: {"brandName":"博德酒馆"}
```

平台租户列表接口 `GET /api/platform/v1/tenants` 增加 `brandName` 字段。

开店向导创建租户时，`brand_name` 默认等于租户名称。

## 公开品牌查询

登录前页面根据租户码读取品牌文案：

```text
GET /api/v1/public/branding?tenantCode=bode
→ {"code":0,"data":{"tenantCode":"bode","brandName":"博德酒馆"}}
```

该接口只返回租户码和品牌显示名，不含敏感信息。`somtop` 旧租户码仍兼容为 `starriver` 品牌。

## 页面接入

### 顾客 H5

- `GET /api/v1/customer/public/home?storeId=12` 返回顶层 `brandName`
- 登录后 `GET /api/v1/customer/home` 同样返回 `brandName`
- 登录页、注册页、欢迎语、页面水印、图片 alt、浏览器标题使用品牌文案
- 门店主标题仍使用门店名（博德酒馆）
- H5 在功能页中的图片仍使用 STAR RIVER 全局素材

### 管理后台

- 登录页在输入租户码后调用 `/api/v1/public/branding` 更新品牌文案
- 登录后台的 `me` 响应 `tenant.brandName` 用于后续页面
- 登录页、侧栏、门店栏、页面标题的 kicker、浏览器标题改用品牌文案
- 原组件中几处硬编码「星河酒馆」改为不含品牌的通用说明文案

### 荷官端

- 登录页新增租户码输入框，输入租户码后读取对应品牌
- 登录页品牌标题、品牌首字母、浏览器标题使用品牌文案
- 登录后的 `me` 响应包含 `tenant.brandName`

### 平台运营端

平台运营端自身的 STARRIVER 属于运营方品牌，不随租户切换。租户列表新增品牌显示与编辑入口。

## 验证

```text
后端测试：143 个通过
四个前端构建：customer / admin / dealer / platform 均通过
数据库迁移 V49：新增 brand_name 并回填 STARRIVER / 博德酒馆
公开品牌接口：bode → 博德酒馆，starriver → STARRIVER
管理后台/荷官端 me 响应：tenant.brandName 为所属租户品牌
顾客 H5：public/home 与登录后 home 的 brandName 为所属租户品牌
```

## 后续可扩展

当前品牌配置只包含展示名。后续如需按租户替换 Logo、主色、Banner、PWA manifest 名称或支持英文副标题，可以继续在同一租户配置上扩展；页面需要改为读取对应配置，而不是增加前端静态分支。
