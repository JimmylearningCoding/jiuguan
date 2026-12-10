# 比赛模板运行时接入约定

本分支只实现后台模板编辑与服务端保存校验。公共时钟、Rebuy/Add-on 执行和结算发奖继续由对应模块接入，避免与正在维护的荷官端及用户端冲突。

## 截止与提醒

- `config.blind` 按数组顺序执行，`kind: "BREAK"` 是休息，不计入盲注级别序号。
- `config.liveEventRules.rebuyCutoffLevel` 与 `addOnCutoffLevel` 为盲注级别序号；`0` 表示不限。设置为 `9` 时，允许操作至第 9 级结束，进入下一阶段即截止。
- `rebuyCutoffReminderEnabled` 为布尔值。启用后，第 N 级剩余时间首次进入 `0 < remainingSeconds <= 60` 时提示“Rebuy 即将截止”；每场只提醒一次。正式截止时再显示“Rebuy 已截止”。
- 旧字段 `rebuyCutoffMinutes`、`addOnCutoffMinutes` 仅属于未合并的按开局分钟数实现。合并时需迁移或兼容，避免两种截止口径同时生效。
- 旧 `chipConfig.rebuyTip` 只是自由文本配置，当前主分支没有读取或定时触发逻辑。后台已用提醒勾选项取代该输入。

## 名次奖励

- `config.rewardsByRank` 是按需添加的名次列表；`rank` 为唯一正整数，可跳号；`score` 为非负整数；`items` 可含多个道具。
- `items[].itemId` 对应商品道具。酒卡的 `count` 以 Units 保存（`1000 Units = 1 张`）；后台以张数显示。当前主分支的 `TICKET` 同时覆盖旧酒水券，游戏卡道具需随新资产模型合并后明确映射。
- `rankRewards` 是为旧结算接口保留的扁平道具列表。当前主分支的结算仅发同一名次的第一个道具，也未按 `rewardsByRank[].score` 发段位分；合并运行时代码时需逐项发奖、写积分流水并保持幂等。
