# 二维码 / 座位码 / 真实短信

## 一、二维码

### 1. 门店 H5 码

```text
GET /api/v1/admin/qrcodes/store
权限：store:view
返回：image/png
内容：${H5_BASE_URL}/?storeId=11
```

管理后台「运营总览 → 门店二维码」已改为真实可扫 PNG，不再使用 CSS 假格子。

### 2. 单座位码

```text
GET /api/v1/admin/qrcodes/seat?roomId=5&seatNo=1&env=local
权限：battle:view
返回：image/png
内容：${H5_BASE_URL}/?storeId=11&roomId=5&seatNo=1
```

同时写入 `bt_seat_qrcode`：

```text
tenant_id + store_id + room_id + seat_no + env 唯一
qr_url 保存实际 H5 地址
```

### 3. 整桌 ZIP

```text
GET /api/v1/admin/qrcodes/room/{roomId}/zip?env=local
权限：battle:view
返回：application/zip
文件名：room-{roomId}-seat-{n}.png
```

### 4. 管理后台

新增「座位管理」页面：

- 牌桌列表
- 单桌座位网格
- 每个座位真实二维码
- 单座下载 PNG
- 整桌下载 ZIP
- `env` 区分 local/trial/release

「运营总览」的门店码也使用真实二维码。

### 5. 顾客扫码后

二维码打开的是：

```text
http://localhost:5276/?storeId=11&roomId=5&seatNo=1
```

顾客 H5 登录后会自动解析 `roomId/seatNo`，调用：

```text
GET /api/v1/customer/seat?roomId=5&seatNo=1
```

提示：

```text
座位已占用：玩家名
座位 1 空闲，可呼叫荷官
```

手机摄像头扫码需要 HTTPS；生产域名下才稳定。本地 HTTP 可用手动输入回退。

### 6. 配置

```yaml
somtop:
  h5:
    base-url: ${H5_BASE_URL:http://localhost:5276}
  qr:
    env: ${QR_ENV:local}
```

生产：

```text
H5_BASE_URL=https://huc.somtop.tv
QR_ENV=release
```

### 7. 数据模型

直接复用已有：

```text
bt_seat_qrcode
  tenant_id, store_id, room_id, seat_no, env, qr_url
```

V16 删除早期演示的 `dlr.example.com` 假地址；真实地址由接口按当前 H5 域名生成。

## 二、短信

### 1. 本地

```yaml
somtop:
  sms:
    fixed-code: "123456"
    expose-code: true
```

顾客页面显示 debugCode，便于联调。

### 2. 生产阿里云

实现类：

```text
com.somtop.modules.identity.application.AliyunSmsSender
```

启用方式：

```text
SMS_PROVIDER=aliyun
ALIYUN_SMS_ACCESS_KEY_ID=...
ALIYUN_SMS_ACCESS_KEY_SECRET=...
ALIYUN_SMS_SIGN_NAME=...
ALIYUN_SMS_TEMPLATE_CODE=...
ALIYUN_SMS_REGION_ID=cn-hangzhou
```

模板参数：

```json
{"code":"123456"}
```

同时必须：

```yaml
somtop:
  sms:
    fixed-code: ""
    expose-code: false
```

否则仍然使用固定码/页面回显。

### 3. 当前验证边界

- 本地 log provider 已验证。
- 阿里云签名/请求代码已实现。
- **没有真实阿里云账号密钥，所以未实际发送到手机**。
- 生产必须用真实密钥、签名、模板做一次真机验证。

### 4. 安全

- 不要提交 AccessKey。
- 生产关闭 debugCode/fixed-code。
- 建议后续加 60 秒/手机号 + 每日上限频控。
- 短信失败时前端只提示发送失败，不暴露供应商错误。

## 三、验证

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/qr_sms_smoke.py
```

当前 **8 项 PASS**：

- 门店码 PNG
- 单座码 PNG
- 整桌 ZIP
- 9 个座位的 ZIP 文件
- 座位码数据库记录
- QR 内容包含 roomId/seatNo
- 顾客查座
- 本地短信 debugCode

全量测试合计 **282 PASS**。

## 四、生产需要替换

| 项 | 当前 | 生产 |
| --- | --- | --- |
| H5 域名 | localhost | `https://huc.somtop.tv` |
| QR env | local | release |
| 二维码图片 | 服务端 ZXing 生成 | 同左 |
| 对象存储 | 本地 uploads | COS/OSS |
| 短信 | log/debugCode | 阿里云 |
| 频控 | 无 | Redis 限流 |
| 真机扫码 | HTTP localhost | HTTPS 域名 |
