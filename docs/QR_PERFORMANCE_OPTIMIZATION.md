# 后台二维码加载性能优化（P0）

**日期**：2026-12-16  
**范围**：管理后台的门店码、桌台座位码、卡座点单码  
**目标**：减少刷新/切换页面时重复生成 PNG、重复写数据库和串行加载图片。

## 一、优化前的问题

```text
门店二维码：AdminDashboard 每次挂载都请求 /qrcodes/store，服务端重新用 ZXing 生成 PNG。
座位码：AdminSeats 逐个座位 await 请求 /qrcodes/seat；每个请求先 ensureSeatCode 写数据库，再生成 PNG。
卡座码：每次打开弹窗都重新请求 PNG。
```

二维码内容本身是稳定的 H5 URL，没有必要因为页面刷新而重新生成图片。

## 二、本次 P0 改动

### 1. 服务端 PNG 内存缓存

`QrCodeService.png(content, size)` 增加有上限的内存缓存：

```text
cache key = size + ":" + 二维码内容
TTL = 1 小时
最大条目 = 2000
```

二维码内容变化（例如 H5 base URL 变化）会自动产生新 key，不会错误复用旧图。

### 2. 座位码 GET 接口改为只读

```text
GET /api/v1/admin/qrcodes/seat
```

现在只：

```text
校验牌桌/座位
返回（或从缓存读取）PNG
```

不再执行 `ensureSeatCode` 的 INSERT/UPDATE。

显式重新生成改为：

```text
POST /api/v1/admin/qrcodes/seat?roomId=&seatNo=&env=
```

只有点击“重新生成”或“生成”时才写数据库。

### 3. 前端会话级 QR Blob 缓存

新增 `web/apps/admin/src/qrCache.ts`，按以下维度缓存 Blob：

```text
store:{storeId}
seat:{storeId}:{roomId}:{env}:{seatNo}
booth:{storeId}:{boothId}
```

缓存上限 300 条，按插入顺序淘汰最旧条目。

管理后台内切换页面、重新打开座位码弹窗、重新打开卡座码弹窗时，不再重复请求同一张二维码。

### 4. 座位码并行加载

原来：

```text
for (const seat of seats) await loadSeatImage(seat)
```

现在最多 4 个并发 worker 加载，既减少等待时间，也避免一次打开太多请求。

### 5. Blob URL 生命周期处理

```text
切换座位图/环境前释放旧 blob URL
桌面码组件卸载时释放
卡座弹窗关闭时释放
座位码组件卸载时释放
```

避免重复刷新和切换导致的内存占用。

## 三、涉及文件

```text
server/src/main/java/com/somtop/modules/qr/application/QrCodeService.java
server/src/main/java/com/somtop/modules/qr/api/QrCodeController.java
server/src/test/java/com/somtop/modules/qr/application/QrCodeServiceTest.java
server/src/test/java/com/somtop/modules/qr/api/QrCodeControllerTest.java
web/apps/admin/src/AdminDashboard.vue
web/apps/admin/src/AdminSeats.vue
web/apps/admin/src/qrCache.ts
```

## 四、验证结果

### 后端单元测试

```text
完整后端测试：106 个通过
```

新增测试覆盖：

```text
同一二维码内容第二次直接从缓存返回
不同内容/尺寸不会复用缓存
GET /qrcodes/seat 不调用 ensureSeatCode
POST /qrcodes/seat 才会显式写数据库
```

### 生产接口验证

读取座位的 GET 接口三次后，数据库 `updated_at` 保持不变：

```text
GET /qrcodes/seat?roomId=1&seatNo=1&env=release
→ 数据库 updated_at 不变
```

显式重新生成：

```text
POST /qrcodes/seat?roomId=1&seatNo=1&env=release
→ 成功，updated_at 正常更新
```

门店二维码连续请求返回相同 PNG：

```text
第一次：9539 bytes
第二次：9539 bytes
SHA-256 前缀一致：a1e7da78032a
```

### 管理后台 UI 验证

```text
首次进入运营总览：/qrcodes/store 请求 1 次
切换到玩家列表再回到运营总览：仍然只有 1 次
→ 门店码命中前端会话缓存

首次打开 1 号桌座位码：/qrcodes/seat 请求 9 次（9 个座位）
关闭后离开再回来打开同一桌：仍然 9 次
→ 座位码命中前端会话缓存

首次打开卡座点单码：/qrcodes/booth 请求 1 次
关闭后再次打开：仍然 1 次
→ 卡座码命中前端会话缓存
```

前端管理后台构建通过。

## 五、仍可继续优化的方向（P1）

```text
HTTP ETag / Cache-Control: private，减少整页刷新时的网络传输
房间座位码批量接口，一次返回桌面所有 PNG 或清单
IndexedDB 持久化二维码 Blob，支持浏览器整页刷新后的本地缓存
多实例部署时把 PNG 缓存换到 Redis/对象存储
```

当前 P0 已覆盖：

```text
服务端不重复生成
GET 不写数据库
前端同会话内不重复请求
座位图片并行加载
```

浏览器整页强制刷新时仍会重新发请求，但服务端缓存已经避免重复 ZXing 渲染；后续做 ETag/HTTP 缓存可以进一步降低这部分等待。
