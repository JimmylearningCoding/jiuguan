# 酒卡与酒水套餐复刻记录

> **2026-12-09 后续需求修订**：本文记录原系统复刻时的旧实现，不代表新的结算口径。商家自行配置套餐价格及游戏卡/酒卡张数；顾客扫码选套餐，在荷官 POS 付款后由荷官确认套餐，系统建订单并发两类卡；所有饮品只能消耗酒卡。具体开发和验收以 `docs/H5_REPLICA_MASTER_PLAN.md` 的最新规则及 D3/C3、D5/C5 为准。原 `TICKET`/酒水券组件和现金价模型需要核对改造，不能把本文件的历史 smoke 当成新规则已通过。

**对照**：`https://manager.somtop.tv/orders/catalog`（只读查看）  
**目标**：酒水券、套餐档位、首页酒水套餐三个 Tab。

## 一、线上页面

```text
酒卡与酒水套餐
购买酒卡或酒水套餐，套餐内酒水券为赠送权益

Tab：酒水券 / 套餐档位 / 首页酒水套餐
```

### 酒水券

```text
编号 / 名称 / 简介 / 操作（编辑、删除）
+ 新增酒水券
```

### 套餐档位

```text
已启用 / 已停用
编号 / 套餐名称 / 价格(元) / 赠送酒水券 / 酒卡 / 启用 / 操作
+ 新增套餐
```

### 首页酒水套餐

```text
位置 1 ~ 4
选择套餐
上传图片（正方形，最大 5MB）
保存首页配置
```

## 二、表模型

不需要新增表，复用：

```text
it_item         TICKET / PACKAGE / DRINK_CARD
it_sku          cash_price_cent 现金价
it_component    套餐赠送酒水券、酒卡
it_category     品类
tn_store.settings_json 中的 homeWinePackages
```

首页配置结构：

```json
{
  "homeWinePackages": [
    {"position":1,"itemId":1005,"imageUrl":""},
    {"position":2,"itemId":1006,"imageUrl":""}
  ]
}
```

没有新增迁移。

## 三、接口

复用商品接口：

```text
GET    /api/v1/catalog
POST   /api/v1/catalog/items
PATCH  /api/v1/catalog/items/{id}
DELETE /api/v1/catalog/items/{id}
POST   /api/v1/files
```

新增首页配置：

```text
GET /api/v1/wine/home
PUT /api/v1/wine/home
```

套餐结构：

```text
itemType=PACKAGE
skus[0].cashPriceCent = 价格
components:
  TICKET      -> 赠送酒水券
  DRINK_CARD  -> 酒卡数量
```

## 四、前端

新增 `AdminWinePackages.vue`：

- 酒水券 Tab
- 套餐档位 Tab（启用/停用）
- 首页酒水套餐 Tab
- 新增/编辑/删除酒水券
- 新增/编辑/删除套餐
- 套餐价格、赠送券、酒卡数量
- 首页 4 个位置、套餐选择、图片上传、保存

## 五、验证

新增：

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/wine_smoke.py
```

11 项 PASS：

- 登录
- 种子酒水券/套餐
- 新增酒水券
- 新增套餐
- 套餐价格与组件
- 首页保存
- 首页持久化
- 首页恢复
- 酒水券停用
- 套餐停用

全量 337 PASS。

## 六、差异

| 项 | 当前 |
| --- | --- |
| 酒水券/套餐/首页三 Tab | 已完成 |
| 套餐赠送券/酒卡 | 已完成 |
| 首页图片 | 上传 URL，未做正方形裁剪器 |
| 删除 | 下架保留历史订单 |
| 套餐排序 | 未做拖动排序 |
