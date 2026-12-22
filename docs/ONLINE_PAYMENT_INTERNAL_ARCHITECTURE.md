# 在线支付内部架构与一期实现

**日期**：2026-12-22  
**范围**：在线套餐支付的内部底座，不包含拉卡拉真实接口与商户密钥  
**状态**：一期内部底座已实现，默认关闭；140 个后端测试全部通过（其中在线支付相关新增测试 19 个）
**后续生产接入计划**：[拉卡拉在线支付生产接入与后续工作计划](ONLINE_PAYMENT_PRODUCTION_PLAN.md)

## 一、目标

在拿不到拉卡拉商户资料、密钥、正式接口文档的情况下，先把不依赖具体支付渠道的部分完整落地：

```text
在线支付单
订单与支付的关系
等待支付 / 已支付 / 已关闭 / 失败状态
支付成功后的幂等入账
套餐自动发卡
顾客 H5 支付入口（由功能开关控制，默认关闭）
现有订单、财务、报表对在线支付类型的适配
```

后续拿到拉卡拉资料后，只新增：

```text
LakalaPaymentGateway 适配器
Lakala 正式下单参数和签名
Lakala 回调验签入口
拉卡拉查询 / 退款 / 对账适配
```

业务层和数据库结构不再重写。

## 二、业务边界

### 一期做

```text
套餐在线支付
套餐支付成功后自动发游戏卡和酒卡
POS 套餐继续保留
饮品酒卡订单保持不变
```

### 一期不做

```text
饮品直接现金支付
顾客在线充值
在线退款自动原路退回
拉卡拉真实商户配置
日终对账文件
```

这些能力在接口和状态设计上留出扩展位置，但不在第一阶段强行实现。

## 三、总体架构

```text
Customer H5
    ↓
CustomerOnlinePaymentController
    ↓
OnlinePaymentService
    ├── OnlinePaymentPolicy（功能开关、渠道可用性）
    ├── OnlinePaymentGateway（渠道抽象）
    │      └── MockPaymentGateway（仅开发/测试）
    ├── OrderService
    │      ├── createOnlinePackageOrder()
    │      └── fulfillOnlinePackageOrder()
    ├── OnlinePaymentSettlementService
    │      ├── 标记 PAID
    │      ├── 写 pm_payment
    │      └── 回调幂等记录
    └── OnlinePaymentCallbackMapper
```

核心原则：

```text
订单负责交易内容；
在线支付单负责网关支付；
pm_payment 只在支付成功后作为正式收款台账；
AssetService 负责游戏卡/酒卡入账；
支付回调只相信已验证的网关通知；
所有写操作必须能重试且不重复。
```

## 四、数据库

### 1. pm_online_payment

在线支付单，一笔订单最多一个在线支付单：

```text
id
tenant_id
store_id
player_id
customer_id
order_id
biz_type          PACKAGE_ORDER
biz_id            package order id
out_trade_no      平台支付单号
provider           mock / lakala / ...
channel            支付渠道，例如 WECHAT / ALIPAY / UNIONPAY
amount_cent
status             CREATED / PAID / CLOSED / FAILED
provider_trade_no  渠道交易号
pay_url
expires_at
paid_at
fulfill_status     PENDING / FULFILLED / FAILED
fulfilled_at
fulfill_error
version
created_at
updated_at
```

唯一约束：

```text
out_trade_no
(provider, provider_trade_no)
(biz_type, biz_id)
```

### 2. pm_online_callback

记录渠道通知原始结果与处理状态：

```text
id
tenant_id
store_id
online_payment_id
provider
out_trade_no
provider_trade_no
dedupe_key         渠道通知幂等键
payload_json
signature_valid
process_status
error_message
received_at
processed_at
```

唯一约束：

```text
(provider, dedupe_key)
```

### 3. 不新增退款表（一期）

现有 `pm_refund` 保留给人工/后续在线退款使用。在线退款接口和渠道退款状态将在二阶段接入，避免在没有退款规则和拉卡拉接口时提前固化错误模型。

### 4. 套餐权益快照

套餐订单创建时，在 `od_order_item.snapshot_json` 的 `components` 中保存游戏卡/酒卡数量。

在线支付成功后的发卡使用订单快照，而不是支付时的最新套餐配置，避免顾客付款期间套餐被修改导致权益变化。旧历史订单快照没有 `components` 时，才回退到当前套餐配置。

## 五、订单类型

新增：

```text
od_order.delivery_type = PACKAGE_ONLINE
```

现有的两条链路保留：

```text
PACKAGE_POS  员工确认 POS 收款后发卡
DRINK_CARD   顾客酒卡饮品订单
```

`PACKAGE_ONLINE` 订单创建时：

```text
status = 0（待支付）
没有 pm_payment
没有发游戏卡
没有发酒卡
handler_id = null
```

支付成功后：

```text
写入 pm_payment
发放游戏卡、酒卡
status = 2（已完成）
completed_at = 支付成功时间
```

在线订单不允许走：

```text
OrderService.pay()   员工手工收款
OrderService.deliver() 员工手工送达
OrderService.cancel()  直接取消
```

## 六、幂等模型

### 1. 创建支付请求

H5 请求必须带：

```text
Idempotency-Key
```

服务端转换成订单幂等键：

```text
online:{customerId}:{Idempotency-Key}
```

同一顾客用相同幂等键重复请求：

```text
返回同一订单
返回同一在线支付单
不重复创建订单
不重复调用渠道下单
```

同一幂等键被用于不同套餐或不同顾客：

```text
返回幂等冲突，不复用旧数据
```

数据库最终保障：

```text
od_order.idempotency_key 唯一
pm_online_payment (biz_type, biz_id) 唯一
pm_online_payment.out_trade_no 唯一
```

### 2. 支付成功

支付渠道回调可能重复或并发，幂等处理顺序：

```text
按 out_trade_no 查在线支付单
校验 provider
校验金额 == payment.amount_cent
条件更新 CREATED → PAID
写 pm_online_callback（dedupe_key 唯一）
写 pm_payment（idempotency_key = online:{paymentId}）
发游戏卡（幂等键 online:{paymentId}:game）
发酒卡（幂等键 online:{paymentId}:drink）
条件更新订单为已完成
```

重复回调：

```text
PAID 已存在：不重复写 pm_payment
不重复发卡
不重复更新订单
直接返回成功状态
```

发卡失败：

```text
支付单仍保持 PAID
fulfill_status = FAILED
后续查询/重试时再次尝试发卡
不能回滚已确认的支付结果
```

### 3. 查询

顾客/后台查询支付状态：

```text
GET /api/v1/customer/online-payments/{id}
```

如果支付单 PAID 但 fulfillment 未完成，查询会触发一次安全重试。

## 七、支付网关抽象

接口位于：

```text
modules/payment/gateway/OnlinePaymentGateway.java
```

核心方法：

```text
provider()
create(PaymentInitCommand)
query(outTradeNo)
verifyNotification(rawBody, headers)
```

内部模型不包含拉卡拉专有字段。拉卡拉接入时新增：

```text
LakalaPaymentGateway implements OnlinePaymentGateway
```

真实拉卡拉回调控制器只做：

```text
接收原始请求
交给 gateway.verifyNotification
得到规范化的 PaymentNotification
调用 OnlinePaymentService.handleNotification
返回渠道要求的应答
```

## 八、功能开关

现有两个数据源：

```text
somtop.features.online-pay   全局总开关
tn_store_feature.ONLINE_PAY  门店功能授权
```

在线支付可用条件：

```text
全局开关 = true
AND 门店 ONLINE_PAY = 1
AND 当前配置了可用支付渠道 provider
```

当前代码保持默认关闭：

```text
somtop.features.online-pay: false
provider: none
```

开发/测试可以使用：

```text
PAYMENT_PROVIDER=mock
```

Mock 渠道有第二道保护：只有 `PAYMENT_MOCK_CUSTOMER_IDS` 白名单里的顾客账号才能看到入口和发起 mock 支付，空白名单表示任何人都不可用。内部验收时可以只把测试顾客 ID 加入白名单。

生产不会自动启用 mock 渠道。

## 九、API

### 顾客端

```text
GET  /api/v1/customer/online-payments/availability
POST /api/v1/customer/online-payments/packages
GET  /api/v1/customer/online-payments/{id}
POST /api/v1/customer/online-payments/{id}/mock-pay   （仅 mock 渠道）
```

### 创建请求

```json
{
  "packageId": 1202
}
```

请求头：

```text
Idempotency-Key: <UUID>
```

### 返回的支付会话

```text
id
orderId
status
amountCent
provider
channel
payUrl
expiresAt
fulfillStatus
orderStatus
```

### 后续拉卡拉接入

```text
POST /api/v1/payments/lakala/notify
```

该接口属于真实渠道适配，本期不暴露假回调地址。

## 十、H5 交互（功能开关开启时）

三处套餐购买入口共用同一套在线支付能力：

```text
1. 比赛报名：选择查看菜单 → 点击套餐 → 确认套餐弹窗
2. Rebuy：查看套餐菜单 → 点击套餐 → 确认套餐弹窗
3. 店内服务：套餐卡片 → 套餐详情 → 确认下单在线支付
```

比赛和 Rebuy 的确认弹窗：

```text
显示套餐名称、游戏卡/酒卡数量、价格、当前余额
  ├── 在线支付 → 创建支付单 → 支付状态弹窗
  └── 到店由荷官 POS 收款 → 设置 selectedPackageId 并关闭菜单
```

店内服务套餐详情：

```text
功能开启时显示「确认下单 · 在线支付」
功能关闭时保留原「复制套餐名称」POS 流程
```

在线支付状态弹窗：

```text
等待支付 / 已关闭 / 失败
支付成功，权益发放中
支付成功，权益已到账
每 2 秒轮询一次
```

支付成功后的刷新：

```text
首页、资产、订单、套餐
如果当前在比赛页面，再刷新比赛详情和当前座位
```

支付成功不会自动完成报名或 Rebuy：

```text
游戏卡和酒卡到账后，仍需顾客点击「消耗游戏卡报名」或由现场完成 Rebuy
```

在线支付关闭时：

```text
点击套餐仍然是原逻辑：selectedPackageId 选中后关闭菜单，提示向荷官报套餐名称
菜单文案、店内服务标题也保持原有的咨询口径
```

当前生产环境未配置真实支付渠道，因此线上 H5 仍按关闭状态展示；配置渠道并开启功能授权后，无需再次修改前端即可显示三处入口。

## 十一、测试计划

### 必测

```text
功能关闭时不可用，接口拒绝创建
套餐价格来自服务端，不接受客户端金额
同一 Idempotency-Key 只创建一笔订单和一个支付单
同幂等键换套餐 / 换顾客返回冲突
支付成功只写一次 pm_payment
重复支付通知不重复发卡
金额不一致拒绝结算
非当前顾客不能查询支付单
mock 支付完成后自动发卡并完成订单
支付成功但发卡失败保留 PAID
查询支付状态可安全重试发卡
重复调用 fulfill 不重复发卡
POS 套餐和饮品酒卡流程回归
```

### 后续拉卡拉联调测试

```text
真实签名/验签
回调字段映射
重复回调、乱序回调
回调重放
支付超时和迟到成功
主动查询补单
原路退款
渠道对账
```

## 十二、当前实现清单

```text
db/migration/V48__online_payment_foundation.sql
modules/payment/domain/OnlinePaymentEntity.java
modules/payment/domain/OnlineCallbackEntity.java
modules/payment/infrastructure/OnlinePaymentMapper.java
modules/payment/infrastructure/OnlineCallbackMapper.java
modules/payment/gateway/OnlinePaymentGateway.java
modules/payment/gateway/MockPaymentGateway.java
modules/payment/application/OnlinePaymentPolicy.java
modules/payment/application/OnlinePaymentService.java
modules/payment/application/OnlinePaymentSettlementService.java
modules/payment/api/CustomerOnlinePaymentController.java
modules/tenant/application/StoreFeatureService.java
```

订单侧新增：

```text
OrderService.createOnlinePackageOrder
OrderService.fulfillOnlinePackageOrder
od_order.delivery_type = PACKAGE_ONLINE
od_order_item.snapshot_json.components
```

功能开关仍默认关闭：

```text
application.yml:
  somtop.features.online-pay: false
  somtop.payment.provider: ${PAYMENT_PROVIDER:none}
生产数据库 tn_store_feature.ONLINE_PAY 仍为 0
```

## 十三、当前未实现（需要后续阶段）

```text
拉卡拉真实下单/签名/验签
公开异步回调控制器
主动查询渠道补单
支付超时关闭与迟到成功处理
在线退款/返卡
渠道对账文件
独立在线支付管理页面
```

这些不影响当前内部底座的启用：接入拉卡拉时实现 `OnlinePaymentGateway` 并新增渠道回调控制器即可复用现有订单、支付单、幂等和发卡服务。

## 十四、测试覆盖

```text
OnlinePaymentPolicyTest
OnlinePaymentSettlementServiceTest
OnlinePaymentServiceTest
OnlinePackageOrderTest
OnlinePackageFulfillmentTest
```

覆盖：

```text
默认功能关闭、可配置 provider
门店/全局开关校验
mock 渠道顾客白名单校验（空白名单默认拒绝）
服务端套餐金额与订单快照
同幂等键重复请求不重复建单/调用渠道
同幂等键回放校验
支付金额不一致拒绝结算
重复成功通知不重复写收款
支付成功只发一次游戏卡和酒卡
支付成功但发卡失败保留已支付状态供重试
查询状态时安全重试发放权益
员工不能对 PACKAGE_ONLINE 手工收款、送达、取消、退款
```

前端：

```text
customer 构建通过
admin 构建通过
```

## 十五、上线策略

```text
1. 先上线代码，保持全局开关 false、门店 ONLINE_PAY=0、provider=none
2. 本地/测试环境用 mock provider 完成内部闭环验收
3. 拿到拉卡拉资料后实现 LakalaPaymentGateway
4. 沙箱联调通过后，再开启测试门店 ONLINE_PAY
5. 最后才开启生产门店
```
