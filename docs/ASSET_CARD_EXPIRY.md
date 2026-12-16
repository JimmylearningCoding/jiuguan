# 游戏卡/酒卡有效期调整入口

**日期**：2026-12-16  
**页面**：管理后台 → 玩家资产

## 一、权限

新增权限点：

```text
player:asset:expiry
```

迁移 `V40__asset_expiry_permission.sql` 授予：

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

说明：

```text
老板/店长/超级管理员拥有 player:asset:adjust 和 player:asset:expiry
普通荷官仍保留普通资产调整权限，但不能设置新的有效期，也不能修改已有卡批次有效期
```

部署后已登录的账号需要重新登录，才能把新权限写入 JWT；未重新登录的老板/店长仍按旧的默认 30 天逻辑操作。

## 二、入口一：调整游戏卡/酒卡时设置有效期

在玩家资产的：

```text
游戏卡调整
酒卡调整
```

区域新增：

```text
有效期（天，0=长期）
```

仅在：

```text
当前角色有 player:asset:expiry
且方向为“增加”
```

时显示。

规则：

```text
默认 30 天
填写 0 = 长期有效
填写正整数 = 从当前时间起对应天数
扣减方向不涉及有效期，不显示该字段
```

确认弹窗中增加：

```text
有效期：长期有效
或
有效期：30 天
```

有权限的角色提交时发送 `expireDays`；无权限角色不显示该字段，后端按旧的默认 30 天处理。

后端校验：

```text
无 player:asset:expiry 权限
且 expireDays 不是 null/30
→ 403 当前角色不能调整卡片有效期
```

有权限角色：

```text
expireDays = 0 或 null → 长期有效
expireDays > 0 → now + expireDays
expireDays < 0 → 400
```

## 三、入口二：调整已有卡批次有效期

游戏卡批次/酒卡批次表格新增操作：

```text
调整有效期
```

弹窗内容：

```text
玩家/SID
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
body: { "expireDate": "2027-01-31" } 或 { "expireDate": null }
```

权限：

```text
@PreAuthorize("@perm.has('player:asset:expiry')")
```

限制：

```text
仅允许调整当前玩家的有效卡批次
仅允许 GAME_CARD / DRINK_CARD 类型
批次不存在或剩余数量为 0 → 404
日期格式错误 → 400
```

执行后：

```text
直接更新 as_item_batch.expire_at
写入 ASSET_ITEM_EXPIRY 审计
刷新玩家资产，余额、游戏卡、酒卡、批次列表立即更新
```

## 四、权限验证

生产环境：

```text
owner permissions 包含 player:asset:expiry：是
dealer permissions 包含 player:asset:expiry：否

dealer 调用批次有效期接口
→ 403 无权限

dealer 调用资产调整并传入 expireDays=0
→ 403 当前角色不能调整卡片有效期

owner 调用批次有效期接口（非法日期）
→ 通过权限校验后返回 400 有效期日期格式不正确
```

## 五、功能验证

### 后端测试

```text
完整后端测试：115 个通过
```

新增测试：

```text
AssetServiceTest.updateItemBatchExpirySetsEndOfDayAndAudits
```

### 生产实测

批次：

```text
batchId = 39
玩家 = hzmTest
道具 = 游戏卡
数量 = 5
原到期 = 2027-01-14 22:06:57
```

实际调用 owner 的批次有效期接口设置：

```text
2027-01-15
→ 返回成功
→ 到期时间变为 2027-01-15 23:59:59
→ 版本号增加
```

验证后已恢复生产原值：

```text
expire_at = 2027-01-14 22:06:57.072
version = 1
updated_at = 2026-12-15 22:06:57.076
```

测试产生的 `ASSET_ITEM_EXPIRY` 审计也已清理。

### 页面实测

老板账号登录后：

```text
游戏卡调整显示“有效期（天，0=长期）”输入框，默认 30
酒卡调整显示“有效期（天，0=长期）”输入框，默认 30
游戏卡批次表格出现“操作 → 调整有效期”
点击后弹窗显示：
  玩家 / SID
  资产类型
  批次号
  当前到期时间 2027-01-14 22:06:57
  日期选择器默认 2027-01-14
  “设为长期有效”按钮
  留空/清除 = 长期有效，设置日期后当天 23:59:59 到期
```

管理后台构建通过。

## 六、涉及文件

```text
server/src/main/resources/db/migration/V40__asset_expiry_permission.sql
server/src/main/java/com/somtop/modules/player/api/PlayerController.java
server/src/main/java/com/somtop/modules/player/api/dto/PlayerDtos.java
server/src/main/java/com/somtop/modules/asset/application/AssetService.java
server/src/main/java/com/somtop/modules/asset/infrastructure/ItemBatchMapper.java
server/src/test/java/com/somtop/modules/asset/application/AssetServiceTest.java
web/apps/admin/src/AdminPlayers.vue
```
