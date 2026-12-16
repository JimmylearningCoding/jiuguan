# STAR RIVER 品牌切换

**日期**：2026-12-16  
**范围**：顾客端 H5、管理后台、荷官端、平台运营端、租户/门店数据

## 一、品牌映射

```text
SOMTOP                         → STARRIVER
SOMTOP 上头酒馆                → STARRIVER 星河酒馆
听花酒馆（桥南店）              → 星河酒馆
听花酒馆（管理后台静态文案）      → 星河酒馆
上头管理端                      → STARRIVER 管理端
```

数据迁移：

```text
tn_tenant.id=1
  code: somtop → starriver
  name: 听花酒馆 → STARRIVER
tn_store.id=11
  name: 听花酒馆（桥南店） → 星河酒馆
```

租户登录码兼容：

```text
新登录码：starriver
旧登录码：somtop 仍可登录，服务端自动映射到 starriver
```

技术账号名（如 `somtop_owner`、`somtop_dealer`、`somtop_platform`）暂保持不变，避免影响现有登录凭据；这不是页面品牌文案。

## 二、图片替换

按《STAR-RIVER-网站图片放置指南》放置：

```text
顾客端：
  web/apps/customer/public/sr-hero.jpg   首页顶部门店横幅
  web/apps/customer/public/sr-member.jpg 登录后 MEMBER CLUB 卡片背景

管理端：
  web/apps/admin/public/sr-login.jpg     登录页整屏背景
  web/apps/admin/public/sr-logo.png      登录页品牌标志 / 侧栏品牌标志
```

旧的 `web/apps/customer/public/somtop-hero.png` 已移除。

顾客端：

```text
公开首页和登录后首页的 .c-hero 使用 /sr-hero.jpg
登录后 .c-card.member 使用 /sr-member.jpg
会员卡叠加半透明黑色渐变，确保昵称、等级、游戏卡/酒卡数字可读
```

管理端：

```text
登录页 .login-wrap 使用 /sr-login.jpg
桌面端登录面板位于右侧暗区，酒杯在左侧
手机端登录面板居中并加深遮罩
登录页品牌标志位于表单上方
登录后侧栏使用 /sr-logo.png
运营总览没有门店 Logo 时使用 /sr-logo.png 作为品牌标志
```

## 三、验证结果

### 图片资源

```text
https://huc.shangshui.online/sr-hero.jpg      200 image/jpeg
https://huc.shangshui.online/sr-member.jpg    200 image/jpeg
https://manager.shangshui.online/sr-login.jpg 200 image/jpeg
https://manager.shangshui.online/sr-logo.png  200 image/png
```

### 顾客端

```text
公开首页：
  标题 STARRIVER 顾客端
  门店名 星河酒馆
  首页横幅 /sr-hero.jpg 加载成功
  不含 SOMTOP 品牌文案

登录后首页：
  会员卡背景 /sr-member.jpg 加载成功
  叠加遮罩后文字和数字可读
  门店名 星河酒馆
  品牌字样 STARRIVER
```

### 管理端

```text
登录页：
  背景 /sr-login.jpg 加载成功
  品牌标志 /sr-logo.png 加载成功
  租户码默认 starriver
  登录框位于右侧
  手机端登录框居中、遮罩加深

登录后：
  侧栏品牌标志加载成功
  门店名 星河酒馆
  运营总览 STORE LOGO 显示 STAR RIVER 品牌标志
```

### 平台端

```text
平台名称 STARRIVER
租户列表：租户码 starriver / 名称 STARRIVER
门店列表：门店 星河酒馆
```

### 荷官端

```text
标题 STARRIVER 荷官端
登录页 STARRIVER / STARRIVER · DEALER / STARRIVER 管理端
登录后门店名 星河酒馆
```

### 兼容性

```text
旧租户登录码 somtop 可以登录
新租户登录码 starriver 可以登录
管理端、荷官端和平台端构建通过
后端完整测试 116 个通过
```

## 四、涉及文件

```text
server/src/main/resources/db/migration/V41__star_river_branding.sql
server/src/main/resources/db/migration/V42__tenant_code_starriver.sql
server/src/main/java/com/somtop/modules/identity/application/AuthService.java
server/src/main/java/com/somtop/config/OpenApiConfig.java
web/apps/customer/src/App.vue
web/apps/customer/public/...
web/apps/admin/src/App.vue
web/apps/admin/src/AdminDashboard.vue
web/apps/admin/src/AdminReportExports.vue
web/apps/admin/src/AdminUsers.vue
web/apps/admin/public/...
web/apps/dealer/src/App.vue
web/apps/dealer/public/...
web/apps/platform/src/App.vue
web/apps/platform/public/...
```
