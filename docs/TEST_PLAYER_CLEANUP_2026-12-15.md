# 线上测试玩家清理记录（2026-12-15）

## 一、操作目标

按业务要求保留：

```text
手机号 15800000000（玩家 zzzzzz）
手机号 13800000000（玩家 密码注册测试）
```

删除其余测试玩家的账号及业务关联数据，释放手机号，便于后续重新走注册流程。

删除对象：

```text
手机号 18620667883（玩家 12345）
手机号 18529448190（玩家 2580）
手机号 15202038496（玩家 hzm）
```

对应的内部 ID：

```text
customer_id：3、4、5
player_id：6、7、8
```

## 二、备份

删除前已对 `somtop_prod` 做完整逻辑备份：

```text
/opt/somtop/backups/somtop_prod-pre-test-player-cleanup-20261215-215357.sql.gz
```

备份校验：

```text
gzip -t：通过
包含 CREATE TABLE：76 张表
```

如需恢复，必须在维护时段执行，并停止写操作。恢复命令：

```bash
sudo gzip -dc /opt/somtop/backups/somtop_prod-pre-test-player-cleanup-20261215-215357.sql.gz \
  | sudo mysql somtop_prod
```

## 三、清理范围

在单个事务中删除以下数据：

| 表 | 删除行数 |
|---|---:|
| `od_order` | 7 |
| `od_order_item` | 7 |
| `pm_payment` | 3 |
| `as_wallet` | 3 |
| `as_item_batch` | 33 |
| `as_item_log` | 55 |
| `as_points_account` | 3 |
| `as_points_log` | 9 |
| `rk_score_log` | 9 |
| `bt_battle_action` | 50 |
| `bt_battle_player` | 20 |
| `id_customer_store` | 3 |
| `as_player` | 3 |
| `id_customer` | 3 |

以下候选数据经查询为 0 行，无删除：

```text
pm_refund / pm_recharge / mk_gift_voucher / mk_gift_redeem
as_bonus_batch / as_debt / as_debt_log / as_wallet_log
bt_mtt_move_plan / id_agreement_sign
```

同时清理了被删除顾客的 Redis 刷新令牌，避免旧会话继续刷新；删除的手机号相关短信验证码、发送冷却和密码失败计数一并清理。

## 四、保留内容

保留：

```text
id_customer 2、6
as_player 5、9
id_customer_store（138、158）
玩家 158 的历史参赛记录（bt_battle_player / bt_battle_action）
```

未删除：

- 比赛事件本身的 `bt_battle` 记录：比赛 1-5、7 已无玩家，比赛 6 保留手机号 158 的玩家记录；
- 荷官工时、桌台分配等后台历史数据；
- `sys_audit_log` 历史审计记录；
- 既有订单/收款的审计记录（对应业务数据已删除）。

检查发现：

```text
结果：玩家列表只剩 2 名玩家（138、158）
被删的三个手机号：id_customer 0 行、as_player 0 行
被删玩家订单 0 行、支付 0 行、参赛记录 0 行
138 仍可使用密码登录
186 旧密码登录失败，需重新走验证码注册
```

## 五、后续重新注册

18620667883、18529448190、15202038496 的手机号唯一约束已释放，后续可重新按：

```text
huc.shangshui.online
→ 验证码登录
→ 收到短信验证码
→ 首次注册资料
→ 设置昵称和登录密码
```

再次注册会成为新的 `id_customer` / `as_player` 记录。

如果还要删除已无玩家的测试比赛、审计日志或荷官工时，需要另做一次有业务确认的清理；本次不包含。

## 六、后续：重新添加 15202038496

2026-12-15 后续按业务要求重新创建测试玩家：

```text
手机号：15202038496
昵称：hzmTest
头像：/default-avatar.svg（默认头像）
登录密码：已按业务提供的测试密码设置
```

创建结果：

```text
customer_id：7
player_id：10
SID：P7343312507733
registration_completed：1
passwordSet：true
```

验证结果：

```text
管理后台玩家列表可见 hzmTest
管理后台顾客登录账号：已绑定、登录密码已设置
手机号 + 密码登录成功
昵称和默认头像校验通过
```

创建走的是顾客注册链路；验证码使用受控测试码，没有向该手机号真实发送短信。旧玩家/订单/资产/参赛记录不恢复，新账号资产为 0。
