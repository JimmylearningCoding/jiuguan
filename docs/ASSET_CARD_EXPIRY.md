# 游戏卡/酒卡批次有效期调整入口

**日期**：2026-12-16  
**页面**：管理后台 → 玩家资产

## 一、2026-12-16 入口回退说明

初次开发时，在“游戏卡调整 / 酒卡调整”表单中增加了“有效期（天）”输入框。

实际验收发现该输入会改变原调整表单的横向布局，因此已回退：

```text
移除游戏卡/酒卡调整表单中的有效期输入框
移除对应提示文字
移除调整确认弹窗中的有效期字段
恢复原表单布局
手工调整游戏卡/酒卡继续固定 expireDays=30
```

保留的入口是：

```text
游戏卡批次 / 酒卡批次 → 操作 → 调整有效期
```

## 二、权限

权限点：

```text
player:asset:expiry
```

V40 迁移授予：

```text
OWNER        老板
MANAGER      店长
SUPER_ADMIN  超级管理员
```

不授予：

```text
DEALER
BAR
```

已登录账号需要重新登录，才能把新权限写入 JWT。

后端保护仍然保留：

```text
无 player:asset:expiry 权限
调用资产调整接口并传入 expireDays != 30
→ 403 当前角色不能调整卡片有效期
```

普通荷官仍保留原有资产调整权限，但只能按前端默认 30 天发放。

## 三、入口：调整已有卡批次有效期

游戏卡批次/酒卡批次表格的操作列：

```text
调整有效期
```

仅拥有 `player:asset:expiry` 的角色显示该按钮。

弹窗内容：

```text
玩家 / SID
资产类型
批次号
当前到期时间
新的到期日期
设为长期有效
```

规则：

```text
留空或点击“设为长期有效” → expire_at = NULL
填写日期 → expire_at = 该日期 23:59:59
```

接口：

```text
PATCH /api/v1/players/{sid}/item-batches/{batchId}/expiry
```

请求体：

```json
{ "expireDate": "2027-01-31" }
```

或：

```json
{ "expireDate": null }
```

权限：

```text
@PreAuthorize("@perm.has('player:asset:expiry')")
```

限制：

```text
仅当前玩家的有效卡批次
仅 GAME_CARD / DRINK_CARD
剩余数量为 0 或不存在 → 404
日期格式错误 → 400
```

执行后：

```text
更新 as_item_batch.expire_at
写入 ASSET_ITEM_EXPIRY 审计
刷新玩家资产
```

## 四、验证结果

### 后端

```text
完整后端测试：115 个通过
```

新增测试：

```text
AssetServiceTest.updateItemBatchExpirySetsEndOfDayAndAudits
```

### 权限验证

```text
owner permissions 包含 player:asset:expiry：是
dealer permissions 包含 player:asset:expiry：否

dealer 调用批次有效期接口
→ 403 无权限

dealer 调用资产调整并传入 expireDays=0
→ 403 当前角色不能调整卡片有效期

owner 调用批次有效期接口（非法日期）
→ 权限通过后返回 400 有效期日期格式不正确
```

### 已有批次实际验证

```text
batchId = 39
玩家 = hzmTest
游戏卡 5 张
原到期 = 2027-01-14 22:06:57
```

临时设置：

```text
2027-01-15 → 成功 → 到期变为 2027-01-15 23:59:59
```

验证后已恢复：

```text
expire_at = 2027-01-14 22:06:57.072
version = 1
updated_at = 2026-12-15 22:06:57.076
```

测试审计已清理。

### 页面验证（入口回退后）

```text
游戏卡调整表单：无“有效期（天）”输入框
酒卡调整表单：无“有效期（天）”输入框
表单恢复为方向、数量、原因的原布局
游戏卡批次表：仍有“操作 → 调整有效期”
酒卡批次表：仍有“操作 → 调整有效期”
打开批次弹窗：当前到期时间 2027-01-14 22:06:57
日期选择器默认 2027-01-14
“设为长期有效”按钮存在
```

管理后台构建通过。

## 五、涉及文件

```text
server/src/main/resources/db/migration/V40__asset_expiry_permission.sql
server/src/main/java/com/somtop/modules/player/api/PlayerController.java
server/src/main/java/com/somtop/modules/player/api/dto/PlayerDtos.java
server/src/main/java/com/somtop/modules/asset/application/AssetService.java
server/src/main/java/com/somtop/modules/asset/infrastructure/ItemBatchMapper.java
server/src/test/java/com/somtop/modules/asset/application/AssetServiceTest.java
web/apps/admin/src/AdminPlayers.vue
```
