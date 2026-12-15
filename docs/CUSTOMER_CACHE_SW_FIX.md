# 顾客 H5 仍显示旧位置输入框问题排查

**日期**：2026-12-15  
**现象**：代码已经改为“送达位置下拉框”，但部分顾客浏览器仍然显示旧的手工输入框。

## 一、根因

生产顾客端部署的 JS 已经包含新的位置下拉框，确认生产 bundle 中存在：

```text
送达位置
请选择送达位置
optgroup 吧台 / 桌子 / 卡座
```

问题来自旧版 Service Worker：

```text
缓存名：somtop-customer-v1
策略：对所有 GET 请求 cache-first
```

旧 SW 缓存了旧版 `/`、`/index.html` 和旧 JS。浏览器即使拿到新部署，仍优先返回旧缓存，因此页面继续显示旧手动输入框。

## 二、修复

### 1. Service Worker 缓存版本升级

```text
旧：somtop-customer-v1
新：somtop-customer-v2
```

新 SW 激活时删除旧缓存。

### 2. HTML 改为 network-first

`/`、`/index.html` 和页面导航请求：

```text
优先网络请求（cache: no-store）
→ 成功时更新缓存
→ 网络失败才回退 offline index
```

hashed 静态资源仍保持 cache-first；API 请求不拦截。

### 3. 新 SW 接管后自动刷新一次

顾客端 `main.ts` 增加 `controllerchange` 监听：

```text
新 Service Worker 接管
→ 当前页面刷新一次
→ 后续更新继续走新缓存策略
```

另外，新 SW 激活时如果检测到旧缓存 `somtop-customer-v1`，会主动导航旧客户端一次，让仍停留在旧页面的用户拿到新的 network-first 入口；新页面不再使用这个旧缓存迁移分支。

### 4. Caddy 禁止缓存 HTML 和 SW

生产 Caddyfile 新增：

```text
/ 和 /index.html：Cache-Control: no-store
/sw.js：Cache-Control: no-cache, no-store, must-revalidate
```

防止浏览器或中间缓存继续保留旧入口。

## 三、验证

生产验证：

```text
GET https://huc.shangshui.online/
  Cache-Control: no-store

GET https://huc.shangshui.online/sw.js
  Cache-Control: no-cache, no-store, must-revalidate
  CACHE = somtop-customer-v2
```

顾客端新 bundle 已确认包含：

```text
请选择送达位置
optgroup 吧台 / 桌子 / 卡座
```

## 四、旧浏览器一次性更新

旧版 SW 已经缓存旧页面时，部署后第一次打开可能仍看到旧页面。需要一次性清除旧缓存：

```text
优先：强制刷新
  Mac：Cmd + Shift + R
  Windows：Ctrl + F5

或者：打开带版本参数的地址
  https://huc.shangshui.online/?v=2

或者：浏览器开发者工具
  Application → Service Workers → Unregister
  Application → Storage → Clear site data
```

完成一次清理后，新 SW v2 接管，后续发版会自动走 network-first，不再长期显示旧页面。

手机浏览器可通过清除站点数据或使用无痕模式打开新的 H5 入口，再切回普通模式。
