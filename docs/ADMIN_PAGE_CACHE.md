# 后台比赛配置/比赛记录轻量缓存

**日期**：2026-12-16  
**范围**：管理后台 → 活动管理 → 比赛配置、比赛记录

## 一、原来为什么返回还要刷新

`App.vue` 使用 `v-if` 条件渲染：

```vue
<AdminBattleTemplates v-else-if="view==='battle-settings'" />
<AdminBattleRecords v-else-if="view==='battles'" />
```

切换页面时：

```text
离开比赛配置 → 组件卸载
进入比赛记录 → 新组件挂载并 onMounted 请求数据
返回比赛配置 → 新组件再次挂载并 onMounted 请求数据
```

页面标签只保存了 tab key 和当前 view，不保存组件状态或业务数据。

## 二、本次轻量实现

新增：

```text
web/apps/admin/src/pageCache.ts
```

这是仅存在于浏览器内存的会话缓存：

```text
不写 localStorage
不写磁盘
浏览器刷新后自动消失
退出登录时清空
切换门店会整页刷新，缓存自动消失
```

缓存 key 带有当前门店 ID：

```text
battle-templates:{storeId}
battle-records:{storeId}
```

## 三、比赛配置

缓存内容：

```text
templates
items
rankMode
```

进入页面时：

```text
有缓存：
  立即填充模板列表和商品列表
  仍后台执行一次 load() 刷新最新数据
  页面无需空白等待

无缓存：
  首次正常加载
  加载成功后写入缓存
```

模板保存、启停、初始化默认模板都会重新执行 `load()`，成功后更新缓存。

## 四、比赛记录

缓存内容：

```text
filters
page
rows
total
templates
items
rooms
```

进入页面时：

```text
有缓存且没有指定新的 initialStatus：
  立即恢复筛选条件、分页和比赛列表
  后台再请求最新比赛列表

从运营总览带 initialStatus 进入：
  如果缓存状态和 initialStatus 不一致：
    不展示旧状态的比赛列表
    执行正常加载

后台刷新成功后更新缓存。
```

## 五、缓存清理

```text
点击“退出” / 切换账号 → clearPageCache()
切换门店 → window.location.reload()，内存清空
浏览器整页刷新 → 内存清空
顶部“刷新”按钮 → window.location.reload()，内存清空
```

页面自己的“刷新”按钮仍会请求后端，并更新缓存。

## 六、验证结果

### 首次加载

```text
比赛配置：5 条模板
比赛记录：7 条记录
```

### 缓存返回验证

首次加载完两个页面后，进入运营总览，再屏蔽以下 API：

```text
/api/v1/battle-templates
/api/v1/catalog
/api/v1/rank/system
/api/v1/battles
/api/v1/rooms
```

然后切回比赛配置：

```text
300ms 内仍显示 5 条模板
第一条：听雨赛 · 联赛 · 单桌 · v5
后台请求失败会显示 Network Error，但缓存内容仍可见
```

再切回比赛记录：

```text
300ms 内仍显示 7 条比赛记录
第一条：7 · 听雨赛 · 联赛 · 1号桌 · 已作废
后台请求失败会显示 Network Error，但缓存内容仍可见
```

这说明返回页面时不再依赖 API 返回才能看到内容。

### 构建

```text
管理后台构建通过
```

## 七、涉及文件

```text
web/apps/admin/src/pageCache.ts
web/apps/admin/src/AdminBattleTemplates.vue
web/apps/admin/src/AdminBattleRecords.vue
web/apps/admin/src/App.vue
```
