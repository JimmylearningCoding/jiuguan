# 博德酒馆租户开通记录

**日期**：2026-12-27  
**分支**：`prod/aliyun`  
**操作方式**：通过平台现有开店向导（`/api/platform/v1/onboarding/validate` → `commit`）创建，保留平台审计和幂等记录。

## 开通结果

| 项目 | 值 |
|---|---|
| 租户 ID | `2` |
| 租户码 | `bode` |
| 租户名称 | `博德酒馆` |
| 门店 ID | `12` |
| 门店名称 | `博德酒馆` |
| 门店地址 | 空 |
| 门店状态 | `2`（筹备，按开店向导默认） |
| 套餐 | 标准版（planId `2`） |
| 到期日 | `2027-12-31` |
| 老板账号 | `bode_owner` |

老板初始密码已写入服务器生产凭据文件的新「博德酒馆」段，未写入 Git 仓库。

## 已创建的相关数据

```text
tn_tenant.id=2
tn_store.id=12
id_user.id=12
id_role: 6 个角色（OWNER/MANAGER/DEALER/CUSTOMER/SUPER_ADMIN/BAR）
id_role_permission: 177 条
id_membership: 老板账号绑定门店 12 的 OWNER
tn_store_feature: RANK=1, GIFT=1
pf_feature_grant: RANK=1, GIFT=1
pf_subscription: 标准版，2026-12-27 至 2027-12-31
pf_billing: 2026-12，99900 分，待收
pf_onboarding: DONE，记录已写入
平台审计：ONBOARDING_COMMIT 已写入
```

未授予新租户：

```text
GROUP_BUY
ONLINE_PAY
```

避免把当前仅用于 STAR RIVER 内部验收的 mock 在线支付带入新租户。后续真实拉卡拉接入后再按业务授权。

## 品牌和设计

新租户继续使用现有 `customer` 端全局品牌模板资产：

```text
sr-hero.jpg
sr-member.jpg
sr-logo.png
sr-login.jpg
star-river-logo.svg
```

这些资源是当前四端前端应用的全局文件，不是租户独立上传的素材，因此无需复制文件。

当前未实现“租户独立品牌文案/Logo 配置”。租户名、门店名会显示为 `博德酒馆`；登录页等位置仍沿用 STAR RIVER 的既有视觉和品牌文案。如后续要替换品牌文字或按租户切换 Logo，需要新增品牌配置模型并逐端适配。

## 访问入口

顾客 H5（必须带门店 ID）：

```text
https://huc.shangshui.online/?storeId=12
```

管理后台：

```text
https://manager.shangshui.online
租户码：bode
账号：bode_owner
```

平台运营端：`https://platform.shangshui.online`，可在租户/门店列表看到博德酒馆。

## 未复制的业务数据

本次只创建租户和门店基础资料，未复制 STAR RIVER 的：

```text
商品/规格/套餐
分类
比赛模板/开赛配置
房间/桌台/卡座
段位/赛季/奖励
活动通知
顾客/玩家/资产/订单/财务数据
```

新店开通后应在管理后台按实际需求配置。客户/玩家、订单、资产、财务等业务数据不能跨租户复制。

## 验证结果

已验证：

```text
平台开店校验、提交成功（幂等提交）
租户 2 / 门店 12 / 老板 12 存在
门店名称=博德酒馆，地址为空
老板登录成功，门店列表只有 [12]
管理后台 dashboard 返回 storeName=博德酒馆，h5Url=https://huc.shangshui.online/?storeId=12
顾客公开门店接口：/api/v1/customer/stores?storeId=12 返回博德酒馆
顾客公开首页：/api/v1/customer/public/home?storeId=12 返回博德酒馆且 address 为空
```

另外确认了当前公开顾客门店接口在不带 `storeId` 时仍回退旧租户码 `somtop`，会返回 404；因此新租户 H5 入口必须使用 `?storeId=12`。这是既有行为，本次未改动。

## 平台设置位置

平台运营端可见：

```text
租户：2 · bode · 博德酒馆
门店：12 · 博德酒馆 · 筹备
```

如果新店需要调整为营业状态、授予其他套餐/功能、补充联系人/地址，建议通过平台运营端操作。
