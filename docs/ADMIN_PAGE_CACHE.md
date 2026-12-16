# 后台页面轻量缓存

**日期**：2026-12-16  
**范围**：管理后台中适合缓存 + 后台刷新的配置/查询页面

## 一、实现方式

新增：

```text
web/apps/admin/src/pageCache.ts
```

普通内存缓存：

```text
不写 localStorage
不写磁盘
浏览器刷新后消失
退出登录/切换账号时 clearPageCache()
切换门店时整页刷新自动消失
缓存 key 包含当前门店 ID
```

统一模式：

```text
首次进入：
  正常请求接口
  成功后写入缓存

再次进入：
  立即恢复缓存内容
  后台再请求一次接口
  成功后更新缓存
  后台失败时保留缓存并显示错误
```

## 二、已接入缓存的页面

### 活动管理

```text
公告管理
比赛配置
比赛记录
座位管理
礼包管理
段位系统
```

### 订单管理

```text
商品配置
酒卡与酒水套餐
```

### 财务管理

```text
经营数据汇总
报表导出
工时明细
```

未接入、仍保持原实时逻辑：

```text
运营总览
吧台订单
全部订单
财务对账
收款配置
收款记录
```

## 三、各页面缓存内容

### 礼包管理

```text
gifts
reward-products
catalog items
```

### 座位管理

```text
rooms
booths
```

### 公告管理

```text
notices
```

当前生产公告数据为 0 条，缓存也会保存空数组，后续有新公告时正常写入。

### 段位系统

```text
rank/system data
catalog items
```

额外保护：

```text
有缓存时立即展示
后台请求完成后，如果用户已经开始编辑段位配置，则不再用后台结果覆盖未保存内容
编辑中跳过覆盖，避免后台刷新冲掉输入
```

### 酒卡与酒水套餐

```text
catalog items
wine home positions
```

### 商品配置

```text
categories
catalog items
```

### 报表导出

```text
products
tickets
reports
```

### 工时明细

```text
筛选条件
分页
rows
total
administrators
```

### 经营数据汇总

```text
开始日期
结束日期
玩家 SID
玩家昵称
汇总数据
```

### 比赛配置

```text
templates
items
rankMode
```

### 比赛记录

```text
filters
page
rows
total
templates
items
rooms
```

## 四、缓存失效与清理

### 保存/编辑后

各页面保存、删除、启停、排序操作完成后仍会执行 `load()`，成功后覆盖缓存。

### 退出/切换账号

`App.vue` 的 `doLogout()`：

```text
clearPageCache()
await logout()
```

### 切换门店

当前实现走：

```text
window.location.reload()
```

内存缓存清空。

### 顶部“刷新”

当前实现走：

```text
window.location.reload()
```

内存缓存清空。

### 页面内“刷新/查询”按钮

仍正常请求后端，并更新缓存。

## 五、验证结果

### 1. 缓存命中验证

生产环境登录老板账号，依次首次加载 11 个页面，随后进入运营总览，屏蔽：

```text
/api/v1/*
```

再逐页返回，0.45 秒后比对页面数据，全部一致：

```text
礼包管理：3 条礼包，第一条为新人礼包
座位管理：4 条牌桌记录，第一条为 1号桌
公告管理：0 条（当前生产无公告）
段位系统：当前赛季 S1 赛季
酒卡与酒水套餐：1 条游戏卡道具
商品配置：6 条商品
报表导出：5 张报表卡片
工时明细：4 条工时记录
经营数据汇总：汇总指标完整
比赛配置：5 条模板
比赛记录：7 条比赛记录
```

说明：屏蔽 API 时页面会显示 `Network Error`，但缓存内容仍然可见、字段完整。

### 2. 后台刷新验证

解除屏蔽后实际进入页面，确认后台请求仍会发出：

```text
礼包管理：
  /api/v1/gifts
  /api/v1/gifts/reward-products
  /api/v1/catalog

比赛记录：
  /api/v1/battles
  /api/v1/battle-templates
  /api/v1/catalog
  /api/v1/rooms

段位系统：
  /api/v1/rank/system
```

### 3. 段位编辑保护验证

段位系统有缓存时设置 2.5 秒网络延迟：

```text
进入段位系统
立即修改赛季名称
等待后台请求返回
输入内容仍保留，没有被后台刷新覆盖
```

### 4. 退出登录清空验证

缓存建立后点击“退出”并重新登录，再屏蔽 API 打开礼包管理：

```text
礼包表格行数：0
显示 Network Error
```

说明退出登录后旧账号缓存已清空，不能复用。

### 5. 构建

```text
管理后台构建通过
```

## 六、涉及文件

```text
web/apps/admin/src/pageCache.ts
web/apps/admin/src/App.vue
web/apps/admin/src/AdminBattleTemplates.vue
web/apps/admin/src/AdminBattleRecords.vue
web/apps/admin/src/AdminGifts.vue
web/apps/admin/src/AdminSeats.vue
web/apps/admin/src/AdminNotices.vue
web/apps/admin/src/AdminRankSystem.vue
web/apps/admin/src/AdminWinePackages.vue
web/apps/admin/src/AdminCatalog.vue
web/apps/admin/src/AdminReportExports.vue
web/apps/admin/src/AdminWorklogs.vue
web/apps/admin/src/AdminBusinessData.vue
```
