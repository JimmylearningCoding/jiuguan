# 礼包管理模块迭代记录

**日期**：2026-12-16  
**页面**：管理后台 → 活动管理 → 礼包管理

## 一、前端展示与交互对齐

### 礼包列表

新增“礼包内容”列，直接显示：

```text
游戏卡×1 张 / 酒卡×0.5 张
限定徽章×1 枚
```

列表展示与编辑弹窗中的内容保持一致，不再只看名称和简介。

礼包列表列宽与换行：

```text
表格使用固定列宽
简介、礼包内容允许换行
固定列宽后不再出现简介文字压到礼包内容列
状态标签保持单行显示
```

生产页面实测：

```text
简介列宽 258px，礼包内容列宽 258px
两列 scrollWidth = clientWidth
两列 left/right 边界不重叠
状态标签 white-space: nowrap
```

### 弹窗表单

```text
礼包单位改为下拉选择
奖励物品 Tab 增加新增/编辑入口
礼包弹窗和奖励物品弹窗的校验错误显示在弹窗内
弹窗层级提高，避免被新订单 Toast 遮挡
```

礼包单位下拉：

```text
份 / 个 / 套 / 盒 / 张 / 枚 / 瓶
```

历史数据中如果存在其他单位，会保留下拉选项，不会丢值。

## 二、礼包内容统一为游戏卡 / 酒卡 / 实物

### 可选类型

新增/编辑礼包时，奖励类型只提供：

```text
游戏卡 GAME_CARD
酒卡 DRINK_CARD
实物 PHYSICAL
```

不再提供：

```text
酒水券 TICKET
套餐 PACKAGE
```

### 类型与物品联动

选择奖励类型后，奖励物品下拉只显示对应类型：

```text
游戏卡 → 只显示 itemType=GAME_CARD 的道具
酒卡 → 只显示 itemType=DRINK_CARD 的道具
实物 → 只显示 mk_reward_product 奖励物品
```

同时显示数量单位：

```text
游戏卡：张
酒卡：Units，并显示“≈ x 张”
实物：奖励物品自己的单位（如 枚）
```

数量、单位、有效天数改为有明确表头的网格布局。

酒卡数量步频：

```text
类型 = 酒卡
数量单位 = Units
上下调整步频 = 50 Units
最小值 = 50 Units
换算显示保留两位小数（50 Units = 0.05 张）
```

酒卡数量默认值：

```text
新增礼包内容后切换为酒卡 → 默认 1000 Units
酒卡与其他类型来回切换 → 切换为酒卡时恢复默认 1000 Units
已保存礼包中的已有酒卡数量 → 保持不变（如新人礼包仍为 500 Units）
```

游戏卡和实物数量仍按 1 递增/递减。

礼包内容标题从错误的“玩家每次任选一种”改为：

```text
礼包内容（核销时全部发放）
```

### 后端校验

`GiftService.saveContents` 现在校验：

```text
只允许 GAME_CARD / DRINK_CARD / PHYSICAL
游戏卡/酒卡必须存在且 itemType 匹配
实物必须存在于 mk_reward_product
数量必须大于 0
有效天数不能小于 0
```

`GiftService.redeem` 已补充支持 `GAME_CARD`。

### 历史数据迁移

新增 Flyway `V39__gift_game_card_content.sql`：

```text
将历史 mk_gift_content.reward_type='TICKET' 改为 GAME_CARD
奖励物品改为本门店的游戏卡道具
保留原数量和有效天数
将历史礼包简介中的“精酿券”替换为“游戏卡”
```

生产迁移结果：

```text
新人礼包：
  游戏卡 ×1
  酒卡 500 Units
冠军礼包：
  游戏卡 ×3
  酒卡 1000 Units
限定徽章礼包：
  限定徽章 ×1
```

历史已发放礼包的 `content_snapshot_json` 不会被改写；当前生产 `mk_gift_voucher` 为 0 条。后续如果历史环境存在已发礼包，仍需单独评估旧快照。

## 三、奖励物品新增/编辑/库存管理

### 新增接口

```text
POST /api/v1/gifts/reward-products
PUT  /api/v1/gifts/reward-products/{id}
```

权限：

```text
gift:create
```

### 表单字段

```text
名称
单位（下拉）
库存
允许兑换
状态
```

### 库存管理

修改库存时：

```text
更新 mk_reward_product.stock
写入 mk_reward_product_log
operation_type = ADJUST
```

并写审计：

```text
REWARD_PRODUCT_CREATE
REWARD_PRODUCT_UPDATE
```

奖励物品不提供物理删除，使用“状态/允许兑换”管理，避免历史礼包和库存流水失去引用。

## 四、验证结果

### 单元测试

```text
完整后端测试：113 个通过
```

新增 GiftService 测试：

```text
奖励物品默认值创建
库存修改写入库存调整流水
旧 TICKET 礼包内容被拒绝
```

### 生产 API 实际验证

礼包历史迁移：

```text
V39 迁移成功
新人礼包/冠军礼包内容均为 GAME_CARD + DRINK_CARD
礼包简介已从“精酿券”改为“游戏卡”
```

奖励物品 CRUD 实测：

```text
创建临时奖励物品 → 成功
库存 1 → 修改为 2 → 成功
允许兑换 1 → 0 → 成功
测试记录、库存流水、审计记录已清理
```

礼包 CRUD 实测：

```text
创建临时礼包（游戏卡 + 酒卡 + 实物）→ 成功
编辑礼包名称、简介、酒卡数量 → 成功
测试礼包、内容、审计记录已清理
```

旧类型拒绝：

```text
POST /api/v1/gifts 使用 TICKET
→ 400 礼包奖励仅支持游戏卡、酒卡或实物
→ 数据库没有产生测试礼包
```

### 页面验证

```text
礼包列表出现“礼包内容”列
新人礼包显示：游戏卡×1 张 / 酒卡×0.5 张
冠军礼包显示：游戏卡×3 张 / 酒卡×1.0 张
限定徽章礼包显示：限定徽章×1 枚

编辑礼包弹窗：
  单位是下拉框
  奖励类型只有游戏卡/酒卡/实物
  游戏卡行物品只有游戏卡
  酒卡行物品只有酒卡
  数量、单位、有效天数表头清晰
  酒卡显示 Units 和约等于张数

新增礼包：
  选择酒卡 → 物品下拉只显示酒卡，数量默认 1000，单位 Units
  选择游戏卡 → 物品下拉只显示游戏卡，数量 1，单位 张
  选择实物 → 物品下拉只显示奖励物品，单位随实物显示

奖励物品：
  列表有编辑按钮
  顶部有“+ 新增奖励物品”
  弹窗包含名称、单位、库存、允许兑换、状态
```

空表单校验：

```text
新建礼包直接保存 → 请输入礼包名称
新建奖励物品直接保存 → 请输入奖励物品名称
```

管理后台构建通过。

## 五、涉及文件

```text
server/src/main/java/com/somtop/modules/gift/application/GiftService.java
server/src/main/java/com/somtop/modules/gift/api/GiftController.java
server/src/main/java/com/somtop/modules/gift/api/dto/GiftDtos.java
server/src/main/resources/db/migration/V39__gift_game_card_content.sql
server/src/test/java/com/somtop/modules/gift/application/GiftServiceTest.java
web/apps/admin/src/AdminGifts.vue
docs/GIFT_RANK_MODULES.md
```
