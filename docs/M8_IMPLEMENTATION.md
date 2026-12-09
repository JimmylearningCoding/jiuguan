# M8 实施与验证报告：礼包/核销、周月榜、财务日结、图片上传

**版本**：v1.0  
**日期**：2026-12-09  
**范围**：礼包定义/发放/核销、顾客礼包、周/月榜、段位权益、财务对账/日结、本地图片上传。

## 一、结论

M8 已完成并通过 **22 项端到端断言**；M1–M8 合计 **224 项**。

- Flyway V9/V10 执行通过；新增 1 张 `fn_daily_close`，总表数 71。
- 礼包：定义 → 发放凭证 → 荷官核销 → 券卡入账；发放/核销幂等。
- 榜单：段位榜/酒卡榜支持本周/本月/赛季。
- 财务：收款/退款/订单汇总；日结落库；重复日结 422。
- 图片：本地存储 + `/uploads/**` 静态访问；5MB/类型校验。
- 荷官 H5 礼包核销、顾客 H5 周月榜/礼包/权益已接入。

## 二、数据库变更

### V9__m8_gift_finance.sql

| 项 | 内容 |
| --- | --- |
| 礼包凭证 | `mk_gift_voucher.idempotency_key` 唯一 |
| 核销 | `mk_gift_redeem.idempotency_key` 唯一 |
| 日结 | 新增 `fn_daily_close`（租户+门店+营业日唯一） |
| 权限 | `gift:view/create/issue/redeem`、`rank:view`、`finance:reconcile`、`file:upload` |
| 授权 | 老板全部；店长礼包/榜单/财务/上传；荷官礼包查看/核销/榜单 |
| 种子 | 新人礼包/冠军礼包、2 张演示凭证、酒卡榜周种子 |

### V10__m8_rank_reward.sql

- 补齐「璀璨钻石」段位权益（精酿券 ×3）。

## 三、礼包闭环

```text
老板/店长定义礼包 → 发放给玩家（生成 GIFT-XXXX）
→ 顾客「我的礼包」查看
→ 荷官输入礼包码核销
→ TICKET/DRINK_CARD/PACKAGE 调 AssetService 入账
→ 礼品凭证置为已核销；核销记录留痕
```

关键规则：

1. 发放必须带 `Idempotency-Key`；重复发放返回同一凭证。
2. 核销必须带 `Idempotency-Key`；重复核销返回同一结果。
3. 已核销/过期/作废凭证拒绝再次核销。
4. 核销时按凭证快照发放，后续礼包改内容不影响已发凭证。
5. 礼物内容支持 TICKET / DRINK_CARD / PACKAGE / PRODUCT / PHYSICAL；实物只记录核销，不扣库存。
6. 核销记录逐项写入 `mk_gift_redeem`，券卡流水写 `as_item_log`。

## 四、榜单与权益

| 接口 | 能力 |
| --- | --- |
| `GET /api/v1/customer/rankings?type=rank&period=week` | 本周段位分榜（`rk_score_log` 汇总） |
| `period=month` / `all` | 本月 / 赛季 |
| `type=card&period=week` | 本周酒卡获得榜（`as_item_log` 正向流水） |
| `type=card` | 当前酒卡余额榜（`as_item_batch`） |
| `GET /api/v1/customer/rank` | 赛季、段位、分值、阶梯、`rewards` 权益 |

## 五、财务对账

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/v1/finance/reconciliation?date=` | 毛收款/退款/净额/笔数/订单/按方式 |
| GET | `/api/v1/finance/closes` | 日结历史 |
| POST | `/api/v1/finance/closes` | 日结落库；唯一营业日 |

- 收款口径：`pm_payment.status IN (1,3)`，按 `paid_at` 归日。
- 退款口径：`pm_refund.status=1`，按 `refunded_at` 归日。
- 日结写 `fn_daily_close`，重复日结 422。
- 荷官无 `finance:view`，访问 403。

## 六、图片上传

- `POST /api/v1/files`，`multipart/form-data`，字段 `file`。
- 限制：PNG/JPEG/WebP/GIF，≤5MB。
- 保存到 `somtop.upload.dir`（默认 `./uploads`），返回 `/uploads/yyyy-MM-dd/uuid.ext`。
- `/uploads/**` 免登录静态访问；仅本地上传适配器，后续可替换 COS/OSS。

## 七、前端

### 荷官 H5

- 「礼包」Tab：输入礼包码 → 核销；显示可发放礼包与内容数。
- 核销成功显示礼包名/码；失败展示后端文案。

### 顾客 H5

- 荣誉榜增加「本周/本月/赛季」切换。
- 段位页增加「段位权益」。
- 我的页增加「我的礼包」：码/状态。

## 八、验证

```bash
cd server
mvn test
mvn -DskipTests package
BASE_URL=http://127.0.0.1:8080 python3 scripts/m8_smoke.py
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
| 合计 | **224** |

M8 覆盖：礼包列表/发放/发放幂等/核销/核销幂等/重复核销 422/券卡入账、顾客礼包、顾客越权 403、周榜/月榜/段位权益、财务对账/日结/重复日结、荷官财务 403、图片上传/静态访问。

浏览器实测：

```text
荷官礼物 Tab → 显示礼包 → 输入 GIFT-DEMO-002 → 核销成功
顾客荣誉榜 → 本周/本月/赛季 → 段位权益
顾客我的 → 我的礼包（已核销）
```

## 九、已知边界

| 项 | 说明 |
| --- | --- |
| 后台礼包/财务页面 | API 完成；管理后台对应页面待 M9 补 |
| 实物库存 | `mk_reward_product.stock` 未扣减；实物核销只记录 |
| 图片存储 | 本地磁盘；COS/OSS 适配器待接 |
| 图片压缩/审核 | 未做；仅类型/大小校验 |
| 周月榜时区 | 按服务器/数据库 Asia/Shanghai 营业日 |
| 榜单奖励发放 | 段位权益只展示；自动发券/赛季结算在 M9 |
| 财务导出 | CSV/Excel 导出未做 |
| 扫码摄像头 | H5 仍为输入桌号/座位；摄像头扫码待补 |
| 短信通道 | 本地 debugCode；生产短信未接 |
| 会员等级 | 以段位权益代替；独立会员等级/成长值未建 |

## 十、下一步

M9：管理后台礼包/财务/榜单页面、段位自动奖励、库存扣减、COS/OSS、CSV 导出、摄像头扫码、短信通道、生产加固。
