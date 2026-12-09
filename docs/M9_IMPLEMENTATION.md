# M9 实施与验证报告：后台管理页、库存、自动权益、CSV、SMS/扫码

**版本**：v1.0  
**日期**：2026-12-09  
**范围**：管理后台礼包/财务/榜单/订单页、实物库存扣减、结算后段位权益自动发放、CSV 导出、SMS 适配器、摄像头扫码、生产加固。

## 一、结论

M9 已完成并通过 **14 项端到端断言**；M1–M9 合计 **238 项**。

- 管理后台新增礼包、财务、榜单/段位、订单页面。
- 礼包实物核销扣减库存；库存不足拒绝核销。
- 比赛结算后按当前段位自动补发段位权益；幂等键防重复。
- 财务日结可导出 CSV（UTF-8 BOM，Excel 可直接打开）。
- SMS 抽离 `SmsSender`，本地 log provider 不打印验证码。
- 顾客 H5 增加摄像头二维码扫描；不支持时回退手动输入。
- `mvn test` 通过；四端构建通过。

## 二、管理后台

新增 `web/apps/admin/src/M9View.vue`：

| 页面 | 内容 |
| --- | --- |
| 礼包 | 新建礼包、发放礼包、礼包列表、实物库存 |
| 财务 | 日期查询、毛收/退款/净额、收款方式、日结、CSV 导出、日结历史 |
| 榜单/段位 | 赛季、段位阶梯、段位榜 |
| 订单 | 订单列表、收款/交付/退款 |

浏览器实测：礼包/财务/榜单页面加载与数据渲染正常。

## 三、库存扣减

- `mk_reward_product.stock` 为实物库存。
- 礼包内容 `reward_type=PHYSICAL/PRODUCT` 时，`reward_item_id` 指向 `mk_reward_product.id`。
- 核销使用 `UPDATE ... SET stock=stock-? WHERE stock>=?` 原子扣减。
- 库存不足返回 422；事务回滚，不会发出其他券卡。
- 新增 `限定徽章礼包`（库存 10）用于验证。

## 四、段位权益自动发放

```text
比赛结算
→ 取当前赛季
→ 取玩家当前段位分/段位
→ 查 rk_tier_reward
→ 通过 AssetService 发放
→ item_log 幂等键 tier:{season}:{tier}:{reward}:{player}
```

- 同一赛季/段位/权益/玩家只发一次。
- 段位权益在结算时补发；赛季结算/降级补发在后续版本。
- 新增 `GET /api/v1/rank/reward-logs` 供后台核对。

## 五、CSV 导出

```text
GET /api/v1/finance/export?date=YYYY-MM-DD
```

- 权限 `finance:view`。
- 输出 UTF-8 BOM + `paymentId,orderId,playerSid,playerName,method,amountCent,status,paidAt,remark`。
- `Content-Disposition: attachment`，Excel 直接打开不乱码。
- 管理后台「财务」页一键下载。

## 六、SMS 与扫码

### SMS

- 新增 `com.somtop.common.sms.SmsSender` 接口。
- 默认 `LoggingSmsSender`（`somtop.sms.provider=log`）只记录脱敏手机号，不打印验证码。
- 生产替换为阿里云/腾讯云实现即可；`SmsCodeService` 不变。
- 本地 `expose-code=true` 仍返回 debugCode 便于联调。

### 摄像头扫码

- 顾客首页「扫码」优先使用 `BarcodeDetector` + `getUserMedia`。
- 支持二维码 JSON `{roomId,seatNo}` 或 `roomId=1&seatNo=1`。
- 不支持/无权限时回退手动输入桌号/座位。
- 扫码只查座，不直接占座；落座仍由荷官确认。

## 七、验证

```bash
cd server
mvn test
mvn -DskipTests package
BASE_URL=http://127.0.0.1:8080 python3 scripts/m9_smoke.py
```

| 套件 | 结果 |
| --- | --- |
| M1 | 46/46 |
| M2 | 29/29 |
| M3 | 36/36 |
| M4 | 32/32 |
| M5 | 26/26 |
| M6 | 13/13 |
| M7 | 20/20 |
| M8 | 22/22 |
| M9 | 14/14 |
| 合计 | **238** |

M9 覆盖：实物礼包发放/核销/库存扣减、后台榜单/荷官榜单、荷官财务 403、建赛/报名/落座/开局/结算、结算后段位权益自动入账、CSV header/content-type。

## 八、已知边界

| 项 | 说明 |
| --- | --- |
| COS/OSS | 仍为本地磁盘适配器；对象存储待接 |
| SMS 服务商 | 只有 log adapter；阿里云/腾讯云 SDK 未接 |
| 摄像头扫码 | 真实摄像头未在自动化环境验证；已做能力检测/回退 |
| 库存模型 | 实物奖励通过 `reward_item_id` 指向 `mk_reward_product`；未做入库/盘点 |
| 段位权益 | 结算时补发；赛季结束统一结算/降级未做 |
| 财务导出 | 仅收款 CSV；退款/订单/Excel 多 sheet 未做 |
| 管理后台订单页 | 基础列表/收款/交付/退款；批量/筛选待补 |
| 生产加固 | 限流、权限缓存、审计导出、备份演练仍待补 |
| 会员等级 | 仍以段位权益替代 |

## 九、下一步

M10：生产上线准备 — COS/OSS、短信服务商、限流/权限缓存、备份恢复演练、CI/CD、监控告警、验收测试与上线清单。
