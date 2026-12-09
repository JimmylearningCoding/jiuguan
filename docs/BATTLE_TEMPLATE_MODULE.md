# 比赛配置 / 模板管理复刻记录

> **2026-12-09 后续需求修订**：本文是原系统模板复刻的历史记录。新口径将入场“门票”改为游戏卡，不同比赛的报名、每次 Rebuy、每次 Add-on 各需多少张游戏卡，连同筹码、截止和次数规则，均由商家在后台比赛模板配置；套餐内游戏卡和酒卡张数也由商家自行配置。`entryTicket`、`rebuyOptions` 等旧字段的兼容/迁移应在 P02 核对，不能只改显示名。Rebuy/Add-on 不再单独收 POS 现金。详见 `docs/H5_REPLICA_MASTER_PLAN.md`。

**对照**：`https://manager.somtop.tv/activity/battle-settings`（只读查看）  
**目标**：比赛模板列表、新建、编辑、启停、默认模板初始化，而不是只读列表。

## 一、线上页面

```text
比赛配置
├── 刷新
├── 补齐默认模板
├── 新建模板
├── Tab：启用中 / 已停用
└── 表格
    模板名称 / 模板编号 / 赛制分类 / 桌台模式 / 版本 / 操作
```

操作：

```text
编辑
停用 / 启用
```

编辑页：

```text
新建比赛模板 / 编辑比赛模板
保存模板
Tab：基本信息 / 入场与复活 / 名次奖励
```

基本信息：

```text
模板状态
模板编号（自动生成，保存后不可修改）
模板名称
赛制分类：联赛 / 娱乐赛 / 高阶赛
桌台模式：单桌 / 多桌（非联赛固定单桌）
结算方式：自动发奖 / 人工按名次
奖励名次
```

## 二、线上 API

只读观察到的真实接口：

```text
GET   /admin-api/api/battle-templates?storeId=11
POST  /admin-api/api/battle-templates
PATCH /admin-api/api/battle-templates/{id}
POST  /admin-api/api/battle-templates/initialize-defaults
GET   /admin-api/api/battle-catalog?storeId=11
```

返回字段：

```text
id / name / modelId / settingData
settingData:
  enabled / version / battleType / tableMode / settlementMode /
  rewardRanks / entryTicket / rebuyOptions / rewardsByRank /
  chipConfig / blind / modularEnabled
```

## 三、我们的表模型

已有 `bt_template`：

```text
id / tenant_id / store_id / name / code / battle_type /
table_mode / status / template_version / config_json
```

本次补充：

```sql
-- V18
ALTER TABLE bt_template ADD COLUMN model_id INT NULL;
UPDATE ... 按门店顺序回填 model_id;
ALTER TABLE bt_template ADD UNIQUE KEY uk_template_model
  (tenant_id, store_id, model_id);
```

说明：

- `model_id`：门店内模板编号，新建自动取 MAX+1。
- `code`：内部编码，新建自动 `TPL-00N`，也兼容旧数据。
- `status`：1 启用，0 停用。
- `template_version`：每次保存 +1，并写入 `bt_template_version` 快照。
- `config_json`：保存完整模板配置。

不需要新表。

## 四、后端接口

```text
GET   /api/v1/battle-templates
POST  /api/v1/battle-templates
PATCH /api/v1/battle-templates/{id}
PATCH /api/v1/battle-templates/{id}/status
POST  /api/v1/battle-templates/initialize-defaults
```

新建逻辑：

```text
模板名称必填
模板编号自动生成
赛制/桌台模式规范化
status 默认启用
config 缺省时生成默认配置
写入 template_version=1
```

编辑逻辑：

```text
保留未提交的编码/编号
更新名称/赛制/桌台/状态/配置
version +1
写版本快照
```

启停：

```text
PATCH /battle-templates/{id}/status
{ "enabled": false }
```

同时同步 `config.enabled` 和 `status`。

## 五、前端

新增 `AdminBattleTemplates.vue`：

- 启用中 / 已停用 Tab
- 模板名称、编号、赛制、桌台、版本、操作
- 新建模板
- 编辑模板
- 停用 / 启用
- 补齐默认模板
- 三页签编辑器：
  - 基本信息
  - 入场与复活
  - 名次奖励

已覆盖：

- 模板状态
- 模板编号只读
- 模板名称
- 赛制分类
- 桌台模式
- 结算方式
- 奖励名次
- 入场券展示/扣减顺序
- Rebuy 选项 / 次数 / 欠费
- 筹码配置
- 名次奖励（段位分/套餐/道具）

## 六、验证

新增：

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/battle_template_smoke.py
```

7 项 PASS：

- 登录/列表
- 字段完整
- 默认模板幂等
- 停用
- 停用持久化
- 恢复启用

手工/接口已验证：

- 新建模板 → 自动编号/默认版本
- 编辑名称/配置 → 版本 +1
- 状态切换 → 启用/停用 Tab 正确
- 保存后版本快照写入

## 七、差异/后续

| 项 | 当前 |
| --- | --- |
| 盲注结构 | 数据模型与 JSON 支持，UI 先保留未展开编辑 |
| 多桌选桌 | 模板支持 MULTI，具体比赛选多桌后续补 |
| 名次奖励多道具 | UI 支持多条；与线上全量规则仍有细节差异 |
| 删除模板 | 线上只有停用，不做物理删除 |
| 版本对比/回滚 | 已写 `bt_template_version`，未做版本对比界面 |
| 自动发奖结算 | 继续使用 `config.rankRewards` 兼容现有 M3 结算 |
