# 公告管理模块复刻记录

**对照**：`https://manager.somtop.tv/activity/notices`（只读查看）  
**目标**：后台公告/活动配置与顾客端首页「店内活动」一致。

## 一、线上页面

```text
公告管理
├── 刷新
├── 新增活动
└── 表格
    序号 / 配图 / 标题 / 类型 / 排序 / 生效 / 创建时间 /
    过期时间 / 外部 URL / 备注 / 操作
```

新增/编辑弹窗：

```text
标题
公告类型：普通公告 / 活动角标
过期时间（不填长期有效）
正文 1
正文 2
外部 URL
备注
图片 URL / 上传（PNG/JPEG/WebP，5MB）
生效
```

线上字段语义：

```text
type:   0=普通公告，1=活动角标
status: 0=生效，1=停用
content/content2：正文 1/2
url：外部 URL
remark：运营备注
imgUrl：配图
```

## 二、表模型

已有 `mk_notice` 已包含：

```text
title / type / image_url / body1 / body2 /
sort / enabled / expire_at / external_url
```

本次补充：

```sql
-- V17
ALTER TABLE mk_notice ADD COLUMN remark VARCHAR(255) NULL;
```

不需要新表。

## 三、后端接口

```text
GET    /api/v1/notices
POST   /api/v1/notices
PUT    /api/v1/notices/{id}
DELETE /api/v1/notices/{id}
```

接口兼容两套字段：

```text
content  / body1 / body
content2 / body2
url      / externalUrl
imgUrl   / imageUrl
type     0/1 或 NORMAL/ACTIVITY
status   0=生效 1=停用；兼容 enabled
expireTime / expireAt
```

返回增加：

```text
typeLabel / statusLabel / createdAt / content/content2/url/remark/imgUrl
```

## 四、前端

新增 `AdminNotices.vue`：

- 列表：序号、配图、标题、类型、排序（上移/下移按钮）、生效、创建时间、过期时间、外部 URL、备注、操作
- 新增/修改弹窗
- 普通公告/活动角标切换
- 列表上下按钮调整排序，仅店长及以上可操作
- 生效开关
- 正文 1/正文 2
- 外部 URL、备注
- 图片 URL + 上传
- 过期时间
- 删除确认

## 五、顾客端

顾客首页仍读取 `mk_notice`，只展示：

```text
enabled=1
且未过期
```

新增/停用公告会直接影响顾客首页。

## 补充：字段提示与顾客端展示

新增/编辑弹窗增加字段说明：

```text
公告类型：普通公告为日常通知；活动角标为活动类标识，顾客端以金色标签展示。
正文 1：顾客端公告详情展示的第一段正文。
正文 2：顾客端公告详情展示的第二段正文。
外部 URL：仅支持 http/https；顾客端详情底部显示“打开外部链接”。
图片：顾客端公告详情展示配图。
必填标识：标题显示红色 *，顶部提示“* 为必填项，当前仅标题必填”。
```

顾客端首页公告卡片：

```text
可点击
显示标题、类型中文标签（普通公告 / 活动角标）、正文 1 和“点击查看详情”
活动角标使用金色标签
```

点击后打开公告详情弹窗：

```text
类型标签
标题
配图
正文 1
正文 2
外部 URL 按钮（仅 http/https 且已填写时显示）
```

接口字段：

```text
title
type (NORMAL / ACTIVITY)
body1 -> body
body2
imageUrl
externalUrl
```

备注 remark 仅后台内部使用，不下发顾客端。

## 六、验证

```bash
BASE_URL=http://127.0.0.1:8080 python3 server/scripts/notice_smoke.py
```

**13 项 PASS**：

- 登录/列表
- 字段完整
- 新建
- 活动角标
- 生效状态
- 正文 2
- 备注
- 外部 URL
- 顾客首页可见
- 停用
- 顾客首页过滤
- 删除

全量 295 PASS（M1–M9 238 + UI 14 + 超级管理员 10 + 商品配置 12 + 二维码/座位码 8 + 公告 13）。

## 七、差异/后续

| 项 | 说明 |
| --- | --- |
| 图片存储 | 本地 `/uploads`，生产接 COS/OSS |
| 富文本 | 当前纯文本正文；线上也是 textarea |
| 活动角标 | 顾客端以金色类型标签显示；未做独立角标浮层 |
| 排序 | 使用列表 ↑ / ↓ 按钮调整；支持确认弹窗和权限控制，未做拖拽 |
| 发布/定时 | 通过生效 + 过期时间控制；未做定时任务 |

## 八、时间输入改造

公告过期时间不再要求用户手动输入字符串，也不再依赖浏览器原生英文日期控件，改为项目自研的中文日期时间选择器：

```text
web/packages/ui/src/DateTimePicker.vue
```

支持：

- 中文年/月/星期
- 上/下月、上/下年
- 日历选日
- 小时/分钟下拉选择
- 今天高亮
- 现在 / 清除 / 取消 / 确定
- 日期或日期时间两种模式
- 弹层自动定位、点击外部关闭、Esc 关闭

并提供快捷按钮：

```text
今天 23:59
7 天后
长期有效
```

前端提交时统一转换为后端可解析的：

```text
yyyy-MM-dd HH:mm:ss
```

后端 `NoticeService.parseTime` 同时兼容：

```text
yyyy-MM-dd HH:mm:ss
yyyy-MM-ddTHH:mm
yyyy-MM-ddTHH:mm:ss
带时区 OffsetDateTime
```

同时统一改造：

| 页面 | 字段 | 控件 |
| --- | --- | --- |
| 管理后台公告 | 过期时间 | 自研 DateTimePicker + 快捷按钮 |
| 荷官创建比赛 | 开放报名/开局时间 | 自研 DateTimePicker，默认今天 19:00/20:00 |
| 平台开店向导 | 租户到期日 | 自研 DateTimePicker 日期模式 |
| 财务管理 | 对账日期 | `date` |
| 报表导出 | 日期 | `date` |

荷官端还增加了：

- 开局时间必须晚于开放时间
- 默认时间自动填充
- 不要求用户输入时间格式

这样 PC 和手机都会调用系统日期/时间选择器，不再要求用户记格式。
