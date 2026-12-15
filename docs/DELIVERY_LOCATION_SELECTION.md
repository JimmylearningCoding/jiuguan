# 配送位置选择与后台位置列展示记录

**日期**：2026-12-15  
**范围**：顾客 H5 服务点单、管理后台订单列表

## 一、管理后台订单位置列

管理后台：

```text
https://manager.shangshui.online/
→ 订单管理 → 吧台订单 / 全部订单
```

订单表新增「位置」列，直接显示每张订单的送达位置，例如：

```text
1号桌 1号座
2号桌 5号座
1号卡座
吧台前
```

不再需要展开订单明细才能看到位置。`PACKAGE_POS` 等无配送位置的套餐订单显示 `—`。

## 二、顾客 H5 位置选择

入口：

```text
https://huc.shangshui.online/
→ 服务
→ 选择饮品加入购物车
```

规则：

```text
未扫桌码、未扫吧台码：
  购物车下方显示「送达位置」下拉框
  必须选择：
    吧台前
    具体桌子（1号桌、2号桌、……）
    具体卡座（A1卡座、A2卡座、……）

已扫桌码/当前比赛座位：
  自动绑定为「桌名 + 座号」，只读，不显示下拉框

已扫吧台/卡座二维码：
  自动绑定为「卡座名称（编号）」，只读，不显示下拉框
```

位置选项来自公开接口：

```text
GET /api/v1/customer/public/delivery-locations?storeId=11
```

返回当前门店启用的桌子和卡座：

```json
{
  "tables": [
    {"id": 1, "tableNo": 1, "name": "1号桌", "seatCount": 9}
  ],
  "booths": [
    {"id": 1, "boothNo": 1, "name": "A1卡座"}
  ]
}
```

不再使用手工文本输入配送位置。选择位置后才允许提交订单，未选择时提示：

```text
请选择送达位置
```

位置选择变化会重置订单幂等键，避免同一幂等键提交不同位置。

## 三、生产验证

### 3.1 公共位置接口

生产返回：

```text
tables：1号桌、2号桌、3号桌、4号桌
booths：A1卡座、A2卡座
```

### 3.2 管理后台位置列

使用生产管理账号实际打开订单列表：

```text
表头包含：订单 ID、玩家、玩家昵称、商品、位置、类型、状态、下单时间、支付、操作
```

实际行示例：

```text
订单 #6：1号卡座
订单 #5：1号桌 1号座
订单 #4：2号桌 5号座
```

### 3.3 顾客 H5 未扫码位置选择

使用生产真实顾客账号进入服务页并加入购物车：

```text
购物车下方存在「送达位置」下拉框
选项：
  请选择送达位置
  吧台
    吧台前
  桌子
    1号桌
    2号桌
    3号桌
    4号桌
  卡座
    A1卡座
    A2卡座
```

同时确认：

```text
页面不存在原来的「桌位 / 卡座 / 送达位置」手工输入框
未选择提交时提示「请选择送达位置」
```

### 3.4 扫码绑定只读

打开带 `storeId=11&boothId=1` 的 H5 链接后：

```text
页面显示：送达位置：A1卡座（1号）
说明：已按吧台二维码定位
页面不存在送货位置下拉框
```

## 三之补充、旧页面仍显示手工输入框

生产 bundle 当时已经包含新下拉框，但部分浏览器仍显示旧手动输入框。根因是旧的顾客端 Service Worker 使用 `somtop-customer-v1` 并对 HTML/JS 做 cache-first，导致新部署被旧缓存覆盖。已升级为 `somtop-customer-v2`，HTML/SW 改 network-first，并增加 Caddy no-store；详见 [CUSTOMER_CACHE_SW_FIX.md](CUSTOMER_CACHE_SW_FIX.md)。

旧浏览器需要一次性强制刷新或清除站点数据；之后发版会自动更新。

## 四、代码与测试

后端新增：

```text
CustomerAppController.publicDeliveryLocations
CustomerAppService.publicDeliveryLocations
```

前端修改：

```text
web/apps/admin/src/AdminOrders.vue
web/apps/customer/src/App.vue
```

后端完整测试：91 个通过。管理端和顾客端均已重新构建并部署。
