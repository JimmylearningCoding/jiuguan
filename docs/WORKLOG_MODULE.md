# 工时明细复刻记录

**对照**：`https://manager.somtop.tv/activity/work-logs`（只读查看）  
**目标**：按比赛/赛制/裁判员/日期核对工时，并编辑一场比赛内多名裁判员的工时。

## 一、线上页面

```text
工时明细
按比赛、赛制、裁判员和日期核对实际工时

筛选
  比赛 ID
  比赛类型
  状态
  管理员
  日期范围
  查询 / 重置

表格
  比赛 ID / 比赛名 / 类型 / 开始时间 / 结束时间 /
  裁判员 / 工作时长 / 状态 / 操作

编辑弹窗
  比赛 ID
  裁判员
  工作时长输入框右侧显示“分钟”
  无法计算总工时、工时合计不等、未选裁判员等编辑错误显示在弹窗内部
  + 增加裁判员
  总和必须等于比赛总时长
```

## 二、我们的实现

- `AdminWorklogs.vue`
- 工时分页列表
- 比赛 ID / 比赛类型 / 状态 / 管理员 / 日期筛选
- 工作时长格式化为 `X小时YY分`
- 编辑裁判员工时
- 增加/删除裁判员行
- 总和校验
- 保存后回读

## 三、接口

```text
GET  /api/v1/dealer-work-logs
GET  /api/v1/battles/{battleId}/dealer-work-hours
PUT  /api/v1/battles/{battleId}/dealer-work-hours
```

列表筛选参数：

```text
page / pageSize / battleId / battleType /
status / gmId / start / end
```

编辑保存：

```json
{
  "totalDurationMinutes": 120,
  "rows": [
    {"dealerId": 3, "durationMinutes": 60},
    {"dealerId": 4, "durationMinutes": 60}
  ]
}
```

## 四、表模型

不需要新增表，复用：

```text
bt_work_log
  battle_id
  dealer_id
  minutes
  status
  edited_by
```

`bt_battle` 提供：

```text
start_time / end_time / status
```

保存时按比赛总时长校验所有裁判员分钟数之和。

## 五、验证

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/worklog_smoke.py
```

8 项 PASS：

- 登录
- 列表
- 管理员筛选项
- 行字段
- 编辑详情
- 保存
- 保存回读

全量 **365 PASS**。

## 六、差异

| 项 | 当前 |
| --- | --- |
| 列表/筛选/编辑/总和校验 | 已完成 |
| 管理员多行 | 已完成 |
| 比赛结束时间 | 进行中比赛按当前时间估算总时长 |
| 自动工时 | 荷官开局/结算时记录，后台可人工调整 |
| 导出 | 走报表导出模块 |
