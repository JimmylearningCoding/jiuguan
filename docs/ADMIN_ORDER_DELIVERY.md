# 后台管理确认订单送达功能记录

**日期**：2026-12-15  
**目标**：除荷官端外，后台管理人员也可以确认商品/吧台订单的配送完成状态。

## 一、实现位置

管理后台入口：

```text
https://manager.shangshui.online/
→ 订单管理 → 吧台订单 / 全部订单
```

订单表新增“操作”列：

```text
待配送且当前用户有 order:deliver 权限
→ 显示「确认送达」
```

点击后先弹出确认框，展示：

```text
订单号、玩家、商品、订单类型、送达位置、支付/酒卡数量
```

用户确认后才调用：

```text
POST /api/v1/orders/{id}/deliver
```

取消或关闭确认框不会改变订单状态。

## 二、订单范围和权限

- 仅当前管理员拥有 `order:deliver` 时显示按钮；
- 生产 `OWNER`、`MANAGER` 角色拥有 `order:deliver`；
- `BAR` 角色目前没有 `order:deliver`，如需吧台人员也能确认，需要单独给 BAR 增加该权限；
- 荷官端原有确认送达逻辑保留，不受影响；
- 后端 `OrderService.requireDealerOrderScope` 仅限制荷官按负责桌位访问；后台管理身份不受桌位限制。

当前按钮显示条件：

```text
DRINK_CARD 订单：状态为配送中
非酒卡历史订单：状态为待处理/配送中，且已收款达到应收
PACKAGE_POS 套餐单：自动交付，不显示手工确认按钮
```

## 三、实际验证

使用生产环境的 `somtop_manager` 账号进行浏览器实际操作：

```text
订单 #5：DRINK_CARD · 配送中 · 显示「确认送达」
订单 #4：DRINK_CARD · 配送中 · 显示「确认送达」
订单 #3/#2/#1：已完成 · 不显示按钮
```

点击订单 #4 的“确认送达”：

```text
弹出确认框：
确认订单送达
订单 #4 · 2580（P7246499619905）
商品：矿泉水
类型：酒卡支付
送达位置：2号桌 5号座
支付：5.0 张酒卡
确认后订单状态将变为“已完成”
酒卡在下单时已扣除，本次确认不会再次扣卡
```

操作结果：

```text
点击“取消”后：订单 #4 仍为配送中
再次打开并“确认送达”后：
  订单 #4 → 已完成
  订单 #5 → 仍为配送中
```

数据库核对：

```text
od_order.id=4 status=2
od_order.completed_at=2026-12-15 17:42:31.003

sys_audit_log:
  action=ORDER_DELIVER
  target_type=ORDER
  target_id=4
  user_id=6                 （店长账号）
  params={"drinkCardUnits":5000}

as_item_log:
  订单 #4 只有一条 DRINK_ORDER -5000（下单时扣卡）
  确认送达没有产生新的扣卡流水
```

订单 #4 是本次验证使用的一张测试订单，现已完成；订单 #5 仍保持配送中，可用于后续验收。

## 四、测试

新增后端测试：

```text
DrinkCardOrderTest.adminManagementRoleIsNotRestrictedToDealerTableAssignment
```

验证后台管理身份不会被限制到荷官桌位。

完整后端测试：

```text
91 个测试通过
```

管理后台已重新构建并部署，`manager` 页面返回 `200`。
