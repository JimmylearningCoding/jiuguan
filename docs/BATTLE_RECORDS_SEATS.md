# 比赛记录 / 座位管理复刻记录

**对照**：`https://manager.somtop.tv/activity/battles`、`/activity/seats`（只读查看）  
**目标**：比赛记录页的筛选/详情/工时，以及牌桌、卡座、座位码管理。

## 一、比赛记录

线上页面：

```text
比赛记录
├── 停止刷新 / 刷新
├── 新增比赛
├── 筛选：状态 / 经手人 / 比赛Id / 模板名称 / 玩家ID / 创建时间范围
└── 表格
    比赛Id / 模板名称 / 比赛类型 / 牌桌名 / 状态 / 牌桌 /
    经手人 / 创建时间 / 报名时间 / 预计开局 / 实际开局 /
    结算时间 / 实际结束 / 未确认玩家 / 已确认玩家 /
    备注 / 赛季号 / 操作（查看 / 编辑工时）
```

详情页：

```text
比赛管理
├── 比赛头：名称、ID、模板、状态
├── 基本信息：类型、牌桌、经手人、玩家数、报名/开局/结算/结束
├── 模板规则：模板版本、模式、结算、入场门票、初始筹码、Rebuy、奖励名次
├── 盲注结构
├── 名次奖励
├── 牌桌座位图
└── 参赛玩家表
```

我们的实现：

- `AdminBattleRecords.vue`
- 支持状态、模板、比赛 ID、玩家 SID、创建日期范围筛选
- 表格使用后端扩展字段
- 详情展示模板快照、盲注、奖励、座位、玩家
- “新增比赛”使用模板/牌桌/时间选择器
- “编辑工时”弹窗

### 后端扩展

```text
GET /api/v1/battles
  status / battleId / templateId / playerSid /
  createdFrom / createdTo / page / pageSize

GET /api/v1/battles/{id}
GET /api/v1/battles/{id}/work-logs
PUT /api/v1/battles/{id}/work-logs/{logId}
```

`BattleVO` 新增：

```text
battleType / templateCode / templateVersion / tableNames /
expectedStartAt / createdAt / settledAt / endTime /
createdByName / pendingCount / confirmedCount / remark
```

### 表模型

`bt_battle` 本次补：

```sql
expected_start_at DATETIME NULL   -- 预计开局
remark VARCHAR(255) NULL          -- 备注
```

现有字段继续使用：

```text
open_time        报名时间
start_time       实际开局
settled_at       结算时间
end_time         实际结束
created_at       创建时间
created_by       经手人
snapshot_json    模板只读快照
```

## 二、座位管理

线上页面：

```text
座位管理
├── Tab：牌桌 / 卡座
├── 新增牌桌
└── 牌桌表格
    ID / 牌桌 ID / 名称 / 座位数量 / 创建人 / 创建时间 / 操作
```

牌桌操作：

```text
座位码
删除
```

座位码弹窗：

```text
环境：正式版 / H5版 / H5测试版
已生成 N / M
下载本桌全部
生成本桌全部
每个座位：已生成/未生成、短链、重新生成、复制链接、下载
```

我们的实现：

- `AdminSeats.vue`
- 牌桌/卡座两个 Tab
- 新增牌桌、删除牌桌
- 新增/编辑/删除卡座
- 座位码环境 Tab（release/trial/develop）
- 整桌生成、整桌 ZIP、单座 PNG、复制链接

### 表模型

`bt_room` 新增：

```sql
table_no INT NULL   -- 牌桌 ID，门店内唯一
```

`bt_booth` 新增：

```sql
booth_no INT NULL   -- 卡座号，门店内唯一
```

已有 `bt_seat_qrcode` 继续使用：

```text
tenant_id / store_id / room_id / seat_no / env / qr_url
```

### 接口

```text
GET    /api/v1/rooms
POST   /api/v1/rooms
DELETE /api/v1/rooms/{id}

GET    /api/v1/booths
POST   /api/v1/booths
PUT    /api/v1/booths/{id}
DELETE /api/v1/booths/{id}

GET  /api/v1/admin/qrcodes/room/{roomId}/seats?env=release
POST /api/v1/admin/qrcodes/room/{roomId}/generate?env=release
GET  /api/v1/admin/qrcodes/room/{roomId}/zip?env=release
GET  /api/v1/admin/qrcodes/seat?roomId=&seatNo=&env=
```

## 三、验证

新增：

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/battle_records_seats_smoke.py
```

10 项 PASS：

- 比赛列表
- 记录字段
- battleId 筛选
- 比赛详情
- 详情座位
- 牌桌列表
- 牌桌编号
- 房间座位码列表
- 卡座列表

手工验证：

- 新增牌桌/删除
- 新增卡座/编辑/删除
- 座位码生成整桌
- 座位码图片 9 张
- 比赛详情座位图/玩家表
- 新增比赛入口
- 工时接口

全量 312 PASS。

## 四、差异/后续

| 项 | 当前 |
| --- | --- |
| 停止自动刷新 | 保留手动刷新，未做定时器 |
| 经手人 | 新数据有 created_by；旧种子 created_by 为空显示 — |
| 卡座座位码 | 当前牌桌座位码完整；卡座未单独生成二维码 |
| 删除牌桌 | 有未开始/进行中比赛引用时拒绝 |
| 工时 | 支持列表和编辑；历史种子可能没有工时记录 |
| 盲注结构 | 详情展示快照；模板编辑器暂未展开盲注编辑 |
