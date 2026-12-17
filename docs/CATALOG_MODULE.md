# 商品配置模块复刻记录

> **2026-12-17 需求更新**：商品品类固定为 `套餐 / 精酿 / 啤酒 / 软饮`，旧品类归档；商品类型和套餐组件不再支持 `TICKET` 旧券。旧券商品仍保留给历史段位奖励，但下架并从商品配置隐藏。旧“双人畅饮套餐”已归档。详见 `docs/CATALOG_FIXED_CATEGORIES.md`。

**对照**：`https://manager.somtop.tv/orders/item-definitions`（只读观察）  
**目标**：复刻商品目录/品类/价格/规格/酒卡/上下架，而不是一个只读商品列表。

## 一、线上页面结构

线上「商品配置」：

```text
商品配置
├── 顶部：商品目录 / 酒卡
├── 商品目录
│   ├── 左：商品品类（全部商品、精酿、啤酒、软饮、威士忌；数量；新增品类；拖动排序）
│   └── 右：商品表格
│       ├── 顺序（上/下移）
│       ├── 图标（上传图片）
│       ├── 商品名称
│       ├── 简介
│       ├── 现金价
│       ├── 酒卡价
│       ├── 售卖开关
│       └── 操作：编辑 / 上传图片 / 删除
└── 酒卡：本店酒卡核心资产（Item ID、状态、名称、用途）
```

线上新增商品弹窗字段：

```text
所属品类
商品名称（40）
商品简介（120）
现金售价（元）
商品价格（Units，1000 Units = 1 酒卡）
商品规格（规格组名 / 单选或多选 / 规格值每行一项）
商品图片（PNG/JPEG/WebP，最大 5MB）
是否售卖
```

## 二、我们的表模型

### 已有表，直接复用

| 表 | 用途 |
| --- | --- |
| `it_category` | 品类、图标、排序、显示状态 |
| `it_item` | 商品/券/卡/套餐 |
| `it_sku` | 现金价 `cash_price_cent`、酒卡价 `units_price` |
| `it_component` | 套餐 BOM（券/酒卡/商品） |
| `it_option_group` / `it_option` | 商品规格组/规格值 |

### 本次补充

`V14__catalog_item_category_sort.sql`：

- `it_item.category_id`：商品归属品类。
- `it_item.sort`：商品排序。
- 索引 `tenant_id + store_id + category_id + sort`。
- 演示数据归类与酒卡价示例。

`V15__catalog_live_categories.sql`：

- 对齐线上品类：精酿、啤酒、软饮、威士忌。
- 旧演示品类隐藏。
- 商品重新归类。

## 三、后端 API

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/v1/catalog` | 品类 + 商品 + SKU + 套餐内容 + 规格组 |
| POST | `/api/v1/catalog/categories` | 新增品类 |
| PATCH | `/api/v1/catalog/categories/{id}` | 编辑品类/排序/显示 |
| DELETE | `/api/v1/catalog/categories/{id}` | 删除品类（软删） |
| POST | `/api/v1/catalog/items` | 新增商品 |
| PATCH | `/api/v1/catalog/items/{id}` | 编辑商品/SKU/套餐/规格 |
| PATCH | `/api/v1/catalog/items/{id}/sort` | 商品排序 |
| DELETE | `/api/v1/catalog/items/{id}` | 下架商品（保留历史订单） |
| POST | `/api/v1/files` | 商品/品类图片上传 |

DTO 新增：

- `ItemRequest.categoryId`
- `ItemRequest.sort`
- `ItemRequest.optionGroups`
- `ItemVO.categoryId/sort/optionGroups`

## 四、前端

新增 `web/apps/admin/src/AdminCatalog.vue`：

- 商品目录 / 酒卡两个 Tab。
- 品类侧栏：全部/精酿/啤酒/软饮/威士忌、数量、新增/编辑、排序。
- 商品表格：顺序、图标、名称、简介、现金价、酒卡价、售卖、编辑/上传图片/删除。
- 新增/编辑商品弹窗：品类、名称、简介、现金价、酒卡价、规格组、图片、售卖。
- 套餐商品支持内容/BOM 编辑。
- 图片通过 `/api/v1/files` 上传并回填 URL。
- 酒卡 Tab 展示核心资产信息。

管理后台「商品配置」已改为该独立页面，不再复用「酒卡与酒水套餐」的只读列表。

## 五、验证

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/catalog_smoke.py
```

**12 项 PASS**：

- 品类包含精酿/啤酒/软饮/威士忌
- 新增品类
- 新增商品
- 现金价/酒卡价保存
- 规格组保存
- 编辑售卖状态
- 商品排序
- 持久化验证
- 下架
- 删除品类

M1–M9 既有回归 **238 PASS**；加 UI/超级管理员/商品配置共 **274 PASS**。

## 六、差异/后续

| 项 | 说明 |
| --- | --- |
| 拖动排序 | 当前用上/下移按钮 + 排序值；未做 HTML5 拖拽 |
| 图片存储 | 本地 `/uploads`；线上是 COS，生产替换适配器 |
| 规格影响 SKU | 当前规格组用于展示/客户端选择；规格与独立 SKU 价格矩阵未完全拆分 |
| 商品类型 | 保留我们的 PRODUCT/DRINK_CARD/PACKAGE；`TICKET` 已从商品配置移除，仅保留历史兼容数据；线上是 NORMAL/PACKAGE 编码 |
| 删除 | 采用下架保留历史订单，不做物理删除 |
| 酒卡 Tab | 展示核心资产；线上固定 Item ID 语义已按门店动态识别 |
