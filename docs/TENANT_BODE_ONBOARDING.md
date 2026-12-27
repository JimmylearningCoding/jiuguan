# 博德酒馆租户开通与配置复制记录

**日期**：2026-12-27  
**分支**：`prod/aliyun`  
**开通方式**：平台现有开店向导（`/api/platform/v1/onboarding/validate` → `commit`），保留平台审计和幂等记录。
**品牌配置**：见 [多租户品牌文案配置](TENANT_BRANDING.md)。

## 一、租户开通结果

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

## 二、STAR RIVER 配置复制

除用户、玩家、资产、订单、财务、员工数据外，STAR RIVER 的租户/门店经营配置已复制到博德酒馆。

### 2.1 已复制的配置

| 表 | 数量 | 说明 |
|---|---:|---|
| `it_category` | 9 | 商品分类 |
| `it_item` | 10 | 商品、酒卡、游戏卡、套餐、旧券配置 |
| `it_sku` | 9 | 规格与售价 |
| `it_component` | 6 | 套餐组成 |
| `bt_template` | 5 | 比赛模板 |
| `bt_template_version` | 19 | 模板版本快照 |
| `bt_room` | 4 | 桌台 |
| `bt_booth` | 2 | 卡座 |
| `bt_seat_qrcode` | 28 | 座位二维码，已改为新门店/新桌台地址 |
| `mk_notice` | 8 | 活动通知（含软删除历史记录） |
| `mk_gift` | 4 | 礼包定义 |
| `mk_gift_content` | 5 | 礼包内容，奖励商品已改映射 |
| `mk_recharge_tier` | 3 | 充值档位 |
| `mk_reward_product` | 1 | 实物奖励商品，含库存 |
| `rk_season` | 1 | 段位赛季 |
| `rk_tier` | 6 | 段位等级 |
| `rk_tier_reward` | 0 | 源数据为空 |
| `id_agreement` | 1 | 员工合规与保密协议文本 |

另复制了：

```text
tn_store.settings_json = {"businessDayStart": "12:00"}
tn_store_feature / pf_feature_grant：
  RANK=1, GIFT=1, GROUP_BUY=0, ONLINE_PAY=1
```

`ONLINE_PAY` 虽然继承了原租户的授权配置，但当前生产是 mock 模式，mock 白名单只包含 STAR RIVER 原顾客账号（2/6/7/8/9/10/11/12）。新租户目前没有顾客，新注册顾客也不在 mock 白名单中，所以不会直接获得 mock 在线支付入口。后续接真实拉卡拉时按真实授权和渠道配置启用。

### 2.2 复制的 ID 映射

配置不是直接照搬自增 ID，所有引用关系都重新建了映射。已完成的映射包括：

```text
商品：1001–1207 → 1239–1248（具体以目标库为准）
分类：旧分类 → 42–50
模板：1–5 → 21–25
房间：1/2/4/5 → 18/19/20/21
卡座：1/2 → 9/10
礼包：1/2/3/6 → 19/20/21/22
奖励商品：1 → 6
赛季：1 → 5
段位：7–12 → 25–30
```

以下内容已按新 ID 修改：

```text
it_item.category_id
it_sku.item_id / drink_card_item_id
it_component.package_item_id / comp_item_id
mk_gift_content.gift_id / reward_item_id
bt_template.model_id
bt_template.config_json 中所有 itemId / *ItemId
bt_template_version.template_id / snapshot_json
rk_season.config_json 中的赛季/tier/templateId 引用
rk_tier.season_id
bt_seat_qrcode.room_id / qr_url（storeId=12、roomId=新桌台 ID）
```

### 2.3 没有复制的数据

明确没有复制：

```text
id_user / id_membership / id_role / id_role_permission（员工和角色）
id_customer / id_customer_store（顾客账号）
as_player（玩家）
as_wallet / as_wallet_log / as_item_batch / as_item_log / as_bonus_batch / as_points_*（玩家资产）
as_debt / as_debt_log（欠费）
od_order / od_order_item（订单）
pm_payment / pm_refund / pm_recharge / pm_online_payment / pm_online_callback（支付）
fn_* / pf_billing（财务/账单）
bt_battle / bt_battle_player / bt_battle_table / bt_battle_action / bt_battle_clock*
bt_battle_* 中的实际比赛、玩家、荷官和工时的运行数据
mk_gift_voucher / mk_gift_redeem / mk_gift_content 的玩家兑换数据
mk_reward_product_log / rk_score_log / rk_tier_reward 的历史记录数据
sys_audit_log / sys_outbox（系统运行记录）
```

新租户只有开通时创建的老板账号，以及复制出来的经营配置；没有任何原租户的顾客、玩家、资产、订单、财务或员工数据。

## 三、品牌和设计

新租户继续使用现有 `customer` 端全局品牌模板资产：

```text
sr-hero.jpg
sr-member.jpg
sr-logo.png
sr-login.jpg
star-river-logo.svg
```

这些资源是当前四端前端应用的全局文件，不是租户独立上传的素材，因此无需复制文件。

新租户的页面品牌文案已通过 `tn_tenant.brand_name` 配置为「博德酒馆」。H5、管理后台和荷官端登录页会按租户显示该品牌名；图片、Logo 和整体视觉仍沿用 STAR RIVER 全局素材。

品牌配置、公开接口和平台运营端的编辑方式见：[多租户品牌文案配置](TENANT_BRANDING.md)。

## 四、访问入口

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

## 五、验证结果

已验证：

```text
平台开店校验、提交成功（幂等提交）
租户 2 / 门店 12 / 老板 12 存在
门店名称=博德酒馆，地址为空
老板登录成功，门店列表只有 [12]
管理后台 dashboard 返回 storeName=博德酒馆，h5Url=https://huc.shangshui.online/?storeId=12
管理后台 /v1/catalog 返回 5 个分类、9 个可见商品（源租户为 9 分类/10 商品，含软删除历史行）
管理后台 /v1/battle-templates 返回 5 个模板
管理后台 /v1/rooms 返回 4 个桌台
管理后台 /v1/booths 返回 2 个卡座
管理后台 /v1/recharge-tiers 返回 3 个档位
顾客公开门店接口：/api/v1/customer/stores?storeId=12 返回博德酒馆
顾客公开首页：/api/v1/customer/public/home?storeId=12 返回博德酒馆且 address 为空
模板、模板版本、赛季的 JSON 引用均已逐项深比较验证，无旧租户 itemId/templateId 引用
SKU、套餐组件、礼包内容的所有引用均指向新租户对象
座位二维码全部指向 storeId=12，且 roomId 均存在于新租户桌台
新租户 as_player / id_customer / as_wallet / as_item_batch / as_item_log
  / od_order / od_order_item / pm_payment / pm_refund / fn_daily_close
  / bt_battle / bt_battle_player / mk_gift_voucher / mk_gift_redeem / rk_score_log 均为 0 行
```

另外确认了当前公开顾客门店接口在不带 `storeId` 时仍回退旧租户码 `somtop`，会返回 404；因此新租户 H5 入口必须使用 `?storeId=12`。这是既有行为，本次未改动。

## 六、平台设置位置

平台运营端可见：

```text
租户：2 · bode · 博德酒馆
门店：12 · 博德酒馆 · 筹备
```

如果新店需要调整为营业状态、修改套餐/功能、补充联系人/地址，建议通过平台运营端操作。
