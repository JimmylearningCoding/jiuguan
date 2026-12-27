# 博德酒馆门店码扫码仍显示 STAR RIVER 的处理

**日期**：2026-12-27  
**现象**：用已有 STAR RIVER 顾客登录态的浏览器扫描博德酒馆后台的门店码，进入 H5 后仍显示 STAR RIVER 门店信息。

## 原因

不是二维码本身生成错误：

```text
QrCodeService.storeUrl()
= h5BaseUrl + "/?storeId=" + TenantContext.storeId()
博德酒馆门店码 = https://huc.shangshui.online/?storeId=12
```

博德后台 dashboard 的 `h5Url` 也验证为 `?storeId=12`。

真正原因是 H5 顾客旧会话的优先级：

1. 手机上已经存在 STAR RIVER 顾客的 access token 或 30 天 refresh cookie。
2. 扫码进入 `?storeId=12`。
3. `onMounted` 会先恢复旧租户顾客会话。
4. `boot()` 调 `/v1/customer/me` 后，用旧会话的 `me.storeId`（11）覆盖 URL 里的扫码门店 ID（12）。
5. 后面全部请求都进入 STAR RIVER 的数据上下文，显示 STAR RIVER 信息。

因此主因不是手机静态缓存，而是**同一浏览器里已有另一个租户的顾客登录态**；手机仍缓存旧版 H5 JS 是次要可能，升级后需要刷新页面。

## 修复

修改 `web/apps/customer/src/App.vue` 的扫码启动流程，增加：

```text
reconcileScannedStoreSession()
```

在恢复 token/refresh 后、加载门店和 boot 之前执行：

```text
有扫码 storeId 且有登录态：
  调 /customer/me 获取当前 storeId
  如果相同 → 正常继续
  如果不同且是同一租户 → 调 customerSwitchStore 切到扫码门店
  如果切换被拒绝（跨租户） →
    customerLogout 清掉旧刷新 Cookie
    clearSession 清掉本地 token
    storeId 重置为扫码门店
    加载扫码门店公开页并打开登录
```

没有 `storeId` 的普通 H5 访问不改变现有逻辑。

后端跨租户切换本来就会拒绝（验证返回 403）：

```json
{"code":40301,"message":"不能切换到其他租户门店"}
```

## 验证

```text
顾客 H5 构建通过
H5 新 bundle 已部署
后端 switch-store 跨租户调用返回 403
门店码目标 URL 为 https://huc.shangshui.online/?storeId=12
```

手机验证建议：

1. 刷新 H5 或关闭后重新扫码，让新的 JS 生效；
2. 若浏览器仍保留旧的 STAR RIVER 会话，新的扫码流程会注销旧租户顾客会话、打开博德酒馆的登录页；
3. 重新用博德酒馆顾客手机号登录/注册（目前未复制 STAR RIVER 顾客账号）；
4. 如果仍看到旧的品牌页面，再清除该站点缓存/Service Worker 后重试。
