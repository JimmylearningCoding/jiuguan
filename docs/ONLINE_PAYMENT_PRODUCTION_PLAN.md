# 拉卡拉在线支付生产接入与后续工作计划

**日期**：2026-12-23  
**适用分支**：`prod/aliyun`  
**当前代码基线**：`002012e`  
**关联设计**：[在线支付内部架构](ONLINE_PAYMENT_INTERNAL_ARCHITECTURE.md)

## 一、当前状态与使用原则

### 1.1 已经完成

```text
在线支付单、回调记录表
在线支付状态机基础
支付渠道抽象 OnlinePaymentGateway
MockPaymentGateway
套餐在线订单 PACKAGE_ONLINE
服务端金额计算
订单套餐权益快照
支付成功幂等写 pm_payment
支付成功自动发游戏卡/酒卡
H5 店内服务、比赛报名、Rebuy 三个套餐入口
管理后台订单/玩家/业务数据/订单导出适配
```

后端测试：140 个通过，其中在线支付相关新增测试 19 个。

### 1.2 当前生产状态（截至本文日期）

生产目前是**内部 mock 验收模式**：

```text
ONLINE_PAY_ENABLED=true
PAYMENT_PROVIDER=mock
tn_store_feature.ONLINE_PAY=1
PAYMENT_MOCK_CUSTOMER_IDS=2,6,7,8,9,10,11,12
```

**这个状态不能当作真实支付上线状态。**

原因：

```text
mock 支付不会产生真实现金收入
白名单账号可以零元获得游戏卡/酒卡
没有拉卡拉真实签名和回调验签
没有真实原路退款与对账
```

### 1.3 使用原则

```text
1. 拉卡拉正式适配器未完成前，生产只能做内部验收。
2. 不能把 mock 渠道给真实顾客使用。
3. 真实渠道上线前，必须先把 mock 清出生产环境。
4. 回调处理能力必须独立于“是否允许新支付”：
   即使暂时关闭在线支付入口，已成功支付的订单仍必须能正常入账/发卡。
```

## 二、完整支付链路的目标形态

```text
顾客 H5（店内服务 / 比赛套餐 / Rebuy）
    ↓
POST /api/v1/customer/online-payments/packages
    ↓
服务端校验套餐、玩家、金额、功能开关
    ↓
创建 PACKAGE_ONLINE 待支付订单 + pm_online_payment CREATED
    ↓
LakalaPaymentGateway.create() 调拉卡拉下单
    ↓
返回收银台地址 / JSAPI 参数 / 扫码参数
    ↓
顾客在拉卡拉收银台付款
    ↓
拉卡拉异步通知
    ↓
LakalaPaymentGateway.verifyNotification()
    ↓
OnlinePaymentService.handleNotification()
    ↓
验签、金额、商户号、订单号、状态校验
    ↓
条件更新 CREATED → PAID
    ↓
写 pm_online_callback
    ↓
写 pm_payment（method=LAKALA）
    ↓
OrderService.fulfillOnlinePackageOrder()
    ↓
游戏卡/酒卡入账
    ↓
订单 PACKAGE_ONLINE → 已完成
    ↓
H5 查询状态 / 主动补单 / 财务对账
```

主动查询和对账不是可选功能：

```text
异步回调是主路径；
主动查询 + 每日对账是防掉单、防伪造、防金额差异的必要兜底。
```

## 三、后续开发工作项

### P0：清理验收状态，建立真实上线门禁

上线拉卡拉前必须完成：

```text
[ ] 摘除生产 mock：PAYMENT_PROVIDER 不再为 mock
[ ] 清空 PAYMENT_MOCK_CUSTOMER_IDS
[ ] 如暂不做真实渠道，关闭 ONLINE_PAY_ENABLED、门店 ONLINE_PAY
[ ] 清除/标记 mock 验收产生的测试订单
[ ] 确认没有顾客持有未处理的 mock 支付
[ ] 将 mock 渠道加入生产启动保护（例如生产 profile 不允许 mock）
```

建议新增启动保护：

```text
spring.profiles.active=prod 且 PAYMENT_PROVIDER=mock 时直接拒绝启动，
或者要求显式的 ALLOW_MOCK_IN_PROD=true 才能启动。
```

当前代码还没有这道启动保护，应在真实渠道开发阶段补上。

**当前生产特别注意**：现有 8 个 customer 账号都在 mock 白名单中。若后续把 `PAYMENT_PROVIDER` 切换为真实渠道，`OnlinePaymentPolicy` 的真实渠道不会检查 mock 白名单；届时配合数据库 `ONLINE_PAY=1`，所有现有账号都会立刻看到在线支付入口。因此：

```text
真实渠道切换前，先确认 store feature 和测试范围。
如果需要真实渠道也仅测试账号，需要把白名单做成通用 rollout 能力，
不能只复用当前 mockCustomerIds。
```

### P1：拉卡拉外部准备

需要从拉卡拉/商户运营拿到并确认：

```text
[ ] 签约的线上支付产品名称
[ ] 商户号
[ ] 终端号
[ ] 开放平台 AppID / 应用编号
[ ] API 环境地址（生产、沙箱）
[ ] 签名方式和官方 SDK
[ ] 商户私钥/证书/证书序列号
[ ] 平台公钥/平台证书
[ ] 微信/支付宝/云闪付渠道开通情况
[ ] H5 / JSAPI 场景要求
[ ] 回调域名备案与白名单
[ ] 查询、关闭、退款、退款查询、对账单接口权限
[ ] 沙箱商户和沙箱测试参数
[ ] 费率、结算周期、到账账户
[ ] 退款和手续费规则
[ ] 售后接口人、技术接口人
```

把这份清单作为接入前置，不建议在信息缺失时猜测接口字段。

### P2：实现 LakalaPaymentGateway

当前接口：

```java
public interface OnlinePaymentGateway {
    String provider();
    PaymentInitResult create(PaymentInitCommand command);
    PaymentQueryResult query(String outTradeNo);
    PaymentNotification verifyNotification(String rawBody, Map<String, String> headers);
}
```

后续新增：

```text
com.somtop.modules.payment.gateway.LakalaPaymentGateway
```

必须处理：

```text
[ ] provider() return "lakala"
[ ] 调统一下单 / 聚合收银台下单接口
[ ] 金额统一用分
[ ] 商户订单号使用 out_trade_no，保持唯一
[ ] notify_url / return_url 配置化
[ ] 生成或处理收银台 payUrl
[ ] 如果走微信 JSAPI，返回前端需要的参数，不只是 URL
[ ] 解析渠道交易号、渠道类型、支付时间
[ ] check merchant/app/amount/status
[ ] query() 映射已支付/未支付/关闭/失败
[ ] 商户 request 超时和重试策略，不能让重复请求生成多渠道单
[ ] 日志脱敏，不打印私钥、证书、完整敏感参数
```

配置建议：

```text
PAYMENT_PROVIDER=lakala
ONLINE_PAY_ENABLED=true
PAYMENT_NOTIFY_URL=https://huc.shangshui.online/api/v1/payments/lakala/notify
PAYMENT_RETURN_URL=https://huc.shangshui.online/...
LAKALA_ENV=prod|sandbox
LAKALA_API_BASE_URL=...
LAKALA_MERCHANT_NO=...
LAKALA_APP_ID=...
LAKALA_TERMINAL_NO=...
LAKALA_PRIVATE_KEY_FILE=/etc/somtop/lakala/...
LAKALA_PLATFORM_CERT_FILE=/etc/somtop/lakala/...
LAKALA_CERT_SERIAL_NO=...
```

私钥、平台证书不要进 Git、数据库明文或前端 bundle：

```text
生产密钥文件 root-only 或受限系统用户可读
数据库只放 merchantNo / appId / 环境 / 密钥版本引用
环境变量 / systemd EnvironmentFile 中不要提交到仓库
```

### P3：真实异步回调控制器

后续新增类似：

```text
POST /api/v1/payments/lakala/notify
```

要求：

```text
[ ] SecurityConfig 只精确 permitAll 这个 POST 路径
[ ] 不接受 JWT 作为渠道回调凭证
[ ] 必须先验签，再解析业务字段
[ ] 使用原始请求体验签，不能被 JSON 反序列化改写
[ ] 校验商户号 / AppID / 交易状态 / 金额 / 币种
[ ] 根据 out_trade_no 查找 pm_online_payment
[ ] 回调没有 TenantContext，需从支付单解析 tenantId/storeId
[ ] 处理重复、并发、乱序、重放回调
[ ] 回调原始报文写入 pm_online_callback
[ ] 按拉卡拉要求返回准确的应答（success/ACK）
[ ] 回调入账和发卡失败不丢支付结果
```

回调安全边界：

```text
不能相信：
  X-Store-Id
  前端传来的金额
  前端传来的支付成功
  未经签名的通知

必须：
  验签
  验证交易归属
  使用数据库唯一约束
  条件状态更新
  记录回调审计
```

**注意：目前没有公开回调控制器。**  
在真实控制器接入前，当前外部唯一 mock 入口是受登录和白名单限制的 `/mock-pay`。

### P4：主动查询、超时关闭、迟到成功处理

当前缺口：

```text
OnlinePaymentGateway.query() 已有接口，但还没有被业务调用
无定时关闭任务
无迟到成功callback处理
无后台“查询/补单”按钮
```

后续需要：

```text
[ ] 创建支付后 15 分钟到期
[ ] 到期前可主动查询拉卡拉
[ ] 到期未支付：关闭本地支付单，调拉卡拉关单
[ ] 关闭订单时不能误关已支付订单
[ ] 订单关闭后收到成功回调：记录异常并进入退款/人工处理，不可静默忽略
[ ] 定时任务补偿漏回调
[ ] 回调丢失时 H5 进入“查询中/待确认”状态，而不是永远等待
[ ] 每个支付单维护 last_query_at、last_error、closed_at 等状态字段
```

### P5：在线退款和权益回收

当前代码明确禁止 PACKAGE_ONLINE 自动退款：

```text
OrderService.cancel()
OrderService.refund()
```

这是安全的保守行为，但也意味着真实上线前必须定义规则。

需要业务先确认：

```text
[ ] 支付成功但发卡失败：自动退款还是补发？
[ ] 未发卡：全额原路退款
[ ] 已发卡未使用：是否可退款？如何撤回游戏卡/酒卡？
[ ] 已发卡已使用：是否禁止自动退款
[ ] 部分退款：是否支持？如何分摊？
[ ] 酒卡和赠金按哪个顺序回退？
[ ] 退款失败后人工处理流程
```

建议新增：

```text
pm_online_refund
  id / tenant_id / store_id
  online_payment_id / order_id
  refund_no / provider_refund_no
  amount_cent
  status: CREATED / PROCESSING / SUCCESS / FAILED
  reason / operator_id
  gateway_response / error_message
  created_at / updated_at
```

扩展网关能力：

```text
refund()
queryRefund()
```

退款流程：

```text
管理员发起退款
→ 校验业务规则、卡使用情况、可退金额
→ 创建退款单
→ 调拉卡拉退款
→ 同步/异步确认退款结果
→ 幂等更新退款单
→ 成功后写 pm_refund
→ 按规则撤回未使用权益
→ 订单状态/财务更新
```

退款信息必须是分和唯一退款单号，不允许前端直接决定退款金额。

### P6：财务对账

需要每日对账：

```text
拉卡拉对账单 / 退款账单
    ↔
pm_online_payment
pm_payment
pm_online_refund
pm_refund
od_order
```

对账字段：

```text
out_trade_no
provider_trade_no
amount_cent
payment status
refund_no
refund amount
refund status
merchant no
trade time
```

要能识别：

```text
只回调未入账
只入账无渠道流水
金额不一致
重复支付
重复退款
已关闭但渠道成功
退款失败但本地成功
```

建议增加：

```text
每日定时对账任务
后台异常列表
人工确认/补单/标记处理
对账结果留档
```

### P7：顾客 H5 真实渠道交互

当前 H5 代码已支持三个入口和 mock 支付状态弹窗，但真实渠道还需要继续：

```text
[ ] 非 mock 的 payUrl 不要只直接 window.location.assign 后丢失上下文
[ ] 支付前把 pending payment ID/orderId 存入 sessionStorage 或服务端
[ ] 从收银台返回 H5 后恢复支付单并查询状态
[ ] 微信内 JSAPI 需要公众号 AppID / openid 获取流程
[ ] 支付宝内按渠道要求处理
[ ] 普通浏览器使用 H5 收银台
[ ] 页面关闭后重新打开可继续查询待支付单
[ ] 支付中禁止重复创建支付单
[ ] 支付成功刷新资产、比赛信息、Rebuy 状态
[ ] 支付失败/关闭要能重新购买
[ ] mock 支付按钮只在非生产 mock 测试账号显示
```

三处入口保持不变：

```text
比赛报名套餐菜单
Rebuy 套餐菜单
店内服务套餐详情/确认下单
```

不要在真实支付上线时改坏原有 POS 入口：

```text
在线支付关闭 / 不可用时：原“选择套餐 + 向荷官报名称”逻辑保持不变。
```

### P8：管理后台补齐

当前管理后台只有基础展示适配，仍然缺少：

```text
[ ] 在线支付单列表（按状态/顾客/订单/渠道/时间筛选）
[ ] 在线支付详情（out_trade_no、provider_trade_no、渠道、金额、时间、fulfill）
[ ] 回调记录查看
[ ] 主动查询/补单按钮
[ ] 发卡失败重试入口
[ ] 在线退款页面
[ ] 对账异常页面
[ ] 拉卡拉店铺配置状态（不展示密钥）
[ ] 支付渠道健康检查
```

权限建议：

```text
online-pay:view
online-pay:sync
online-pay:refund
online-pay:config
```

后台配置建议：

```text
商户号 / 终端号 / AppID / 环境 / 启用状态可见
密钥只显示“已配置”及版本，不显示原文
所有退款和人工补单必须留审计日志
```

### P9：经营统计与财务报表

现有适配：

```text
AdminOrders 的 PACKAGE_ONLINE 类型 / 待支付状态 / 在线支付经手人
AdminPlayers 的套餐消费归类
AdminBusinessData 的支付方式文案
OrderExportService 的在线支付类型与支付方式
DealerOverviewService 的套餐实收和套餐订单
```

后续要定义：

```text
[ ] LAKALA 实收纳入正式营收口径
[ ] MOCK 明确排除真实营收统计
[ ] 支付手续费、结算净额与订单应收分开
[ ] 退款冲减营收
[ ] 对账差异不自动当收入
```

**当前已知问题**：管理仪表盘和财务汇总直接按 `pm_payment` 统计，`MOCK` 会进入部分实收汇总；mock 只用于测试，真实上线前必须排除或清除测试数据。

## 四、数据库后续建议

已有：

```text
pm_online_payment
pm_online_callback
od_order.delivery_type = PACKAGE_ONLINE
od_order_item.snapshot_json.components
pm_payment.method = MOCK / LAKALA
```

后续可能新增：

```text
pm_online_refund
```

可能补充字段：

```text
pm_online_payment:
  closed_at
  last_query_at
  last_query_error
  failed_reason
  provider_channel
  raw_notify_status

pm_online_callback:
  provider_event_id
  headers_json
  request_ip
```

可选方案：

```text
pm_payment 增加 online_payment_id
```

当前已用 `idempotency_key = online:{onlinePaymentId}` 进行关联，是否加显式字段可按改动风险决定。

## 五、外部环境和部署检查表

### 5.1 服务器/网络

```text
[ ] ECS 可访问拉卡拉生产 API
[ ] 出网 IP 加入拉卡拉白名单（如果要求）
[ ] 拉卡拉可访问我们的 HTTPS 回调地址
[ ] 回调域名的 DNS、证书、Caddy 路由有效
[ ] 回调路径不被鉴权过滤器拦截
[ ] 回调接口无缓存、无重定向、方法为 POST
[ ] 服务端时间同步
```

当前域名：

```text
huc.shangshui.online
```

建议回调地址：

```text
https://huc.shangshui.online/api/v1/payments/lakala/notify
```

最终以拉卡拉配置要求为准。

### 5.2 环境变量

当前已有：

```text
ONLINE_PAY_ENABLED
PAYMENT_PROVIDER
PAYMENT_NOTIFY_URL
PAYMENT_RETURN_URL
PAYMENT_MOCK_CUSTOMER_IDS
```

后续拉卡拉需增加：

```text
LAKALA_ENV
LAKALA_API_BASE_URL
LAKALA_MERCHANT_NO
LAKALA_APP_ID
LAKALA_TERMINAL_NO
LAKALA_PRIVATE_KEY_FILE
LAKALA_PLATFORM_CERT_FILE
LAKALA_CERT_SERIAL_NO
```

配置入生产流程：

```text
1. 备份 /etc/somtop/somtop.env
2. 通过受控文件注入环境变量
3. 权限保持 root-only 或 systemd 可读
4. 重启 somtop
5. 验证健康检查、支付可用性、回调路由
6. 不把环境变量内容输出到日志或工单
```

### 5.3 发布前检查

```text
[ ] 数据库备份
[ ] 当前 jar/admin/customer/dealer/platform 可回滚版本
[ ] 真实 provider 配置已核对
[ ] mock 已关闭/移除
[ ] 回调验签测试通过
[ ] 支付下单测试通过
[ ] 商户号/金额/订单归属校验测试通过
[ ] 订单待支付、支付成功、发卡成功状态核对
[ ] 支付成功但发卡失败的重试路径验证
[ ] H5 三处入口回归
[ ] POS 套餐、酒卡订单回归
[ ] 健康检查、日志、告警确认
```

## 六、测试计划

### 6.1 当前已有测试

```text
后端：140 tests
在线支付相关新增：19 tests
覆盖：开关、金额、幂等、重复通知、发卡失败、退款禁止、白名单
顾客端/管理端构建通过
生产：mock 下单 + mock 支付 smoke 已成功
```

### 6.2 真实接入前必测

#### 单元测试

```text
[ ] 拉卡拉签名/验签测试向量
[ ] 字段映射：商户号、订单号、交易号、金额、状态、时间
[ ] 成功、失败、待支付、关闭状态映射
[ ] 金额为分，无浮点误差
[ ] 回调重复、乱序、重放
[ ] 回调缺少字段、非法金额、渠道不匹配
[ ] 回调验签失败不写 payment、不发卡
```

#### 数据库集成测试

```text
[ ] MySQL 唯一约束实际生效
[ ] 并发创建相同 Idempotency-Key 只有一个订单/一个支付单
[ ] 并发成功回调只有一个事务更新 PAID
[ ] 回调事务失败时 pm_payment 和支付单状态一致
[ ] 发卡失败保留 PAID 和 FAILED 状态可查
[ ] 重复回调不重复写入 as_item_log
```

建议用独立测试数据库或 Testcontainers MySQL，不要只用 Mockito 测试。

#### 沙箱联调

```text
[ ] 正常支付成功
[ ] 用户取消支付
[ ] 支付失败
[ ] 支付超时
[ ] 主动查询到已支付
[ ] 回调丢失后补单
[ ] 支付成功但发卡异常
[ ] 重复回调
[ ] 金额不一致拒绝
[ ] 商户号/订单号不匹配拒绝
[ ] 关闭订单
```

#### H5 端到端

```text
[ ] 店内服务购买套餐并支付成功
[ ] 比赛报名套餐菜单支付成功
[ ] Rebuy 套餐菜单支付成功
[ ] 微信内置浏览器
[ ] 支付宝内置浏览器
[ ] 手机浏览器
[ ] 支付中关闭页面，重新进入可查询
[ ] 支付成功后资产和比赛页面刷新
[ ] 网络中断/恢复
```

#### 安全测试

```text
[ ] 伪造回调签名
[ ] 篡改金额
[ ] 篡改商户号/AppID
[ ] 重放旧回调
[ ] 他人支付单查询（越权）
[ ] 非白名单账号访问 mock
[ ] 生产不再暴露 mock-pay
[ ] 日志不泄露私钥、证书、敏感报文
[ ] 回调接口不开放其他路径
```

#### 性能/稳定性

```text
[ ] 同订单并发支付（应拒绝或复用同一支付单）
[ ] 重复回调和并发回调
[ ] 大量待支付订单过期清理
[ ] 大批量对账任务
[ ] 渠道接口超时/重试
```

### 6.3 验收标准

```text
1. 顾客成功支付后只产生一笔 pm_payment，且只发一次卡；
2. 重复回调、轮询、重试均不重复发卡；
3. 回调丢失时能主动查询补单；
4. 金额不一致、伪造回调、越权查询全部拒绝；
5. 支付成功但发卡失败不丢失支付结果，可重试；
6. POS 套餐和酒卡原流程无回归；
7. 财务实收、退款、对账与拉卡拉账单可核对；
8. mock 不在生产向真实顾客开放。
```

## 七、建议实施顺序

```text
阶段 0  清理 mock 验收状态、补生产门禁
阶段 1  拿拉卡拉资料、确认产品和渠道
阶段 2  实现 LakalaPaymentGateway + 主机回调 + 沙箱参数
阶段 3  真实查询、超时关闭、H5 真实渠道交互
阶段 4  在线退款、权益回收、财务对账
阶段 5  管理后台流水/查询/退款/对账
阶段 6  安全测试、性能测试、全链路验收
阶段 7  小范围真实支付验证后放量
```

建议的真实上线顺序：

```text
不要直接把 PAYMENT_PROVIDER 切到 lakala 并对全量开放。
先使用测试范围（只允许测试账号或测试订单），
等沙箱、回调、金额校验、发卡和财务对账全部通过后再放宽。
```

## 八、拉卡拉商务/技术资料确认清单

可直接发给拉卡拉对接人：

```text
1. 我们签约的是哪个线上支付产品？
2. 支持哪些支付场景：H5、聚合收银台、微信 JSAPI、支付宝 H5、云闪付？
3. 是否需要微信公众号/小程序 AppID 与 openid？
4. 商户号、终端号、AppID 是什么？
5. 沙箱/生产 API 地址是什么？
6. 使用哪种签名方式和证书？请提供正式文档、SDK、测试向量。
7. 异步通知地址需要如何配置？是否限制 IP 或域名？
8. 回调成功应答格式和重试机制是什么？
9. 查询、关闭、退款、退款查询和对账单接口是否开通？
10. 退款需要什么权限？退款到账时间和手续费规则？
11. 结算周期和对账文件下载方式？
12. 生产上线和沙箱联调联系人是谁？
```

## 九、已知未完成清单

```text
[ ] LakalaPaymentGateway
[ ] 拉卡拉公开回调控制器
[ ] 回调验签
[ ] 主动查询补单
[ ] 超时关闭和迟到成功处理
[ ] 在线退款和权益回收
[ ] 渠道对账
[ ] H5 非 mock 真实渠道交互与支付后恢复
[ ] 管理后台在线支付流水/详情
[ ] 管理后台主动查询/补单
[ ] 管理后台退款/对账页面
[ ] 生产 mock 门禁
[ ] 真实渠道沙箱和安全测试
```

## 十、结论

当前代码解决的是：

```text
在线支付内部底座
套餐在线订单
幂等记账
套餐发卡
三个客户端入口
后台基础展示
```

它还没有解决：

```text
真实拉卡拉通信
真实回调验签
真实退款
真实对账
生产安全门禁
```

因此后续接入拉卡拉时，应按本计划从 P0 开始，不要把当前 mock 验收配置当成生产上线配置。完成本清单后，才具备真正的生产在线支付上线条件。
