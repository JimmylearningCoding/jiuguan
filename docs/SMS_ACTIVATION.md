# 阿里云短信接入与顾客端打通

**适用环境**：阿里云 ECS `8.148.195.31`  
**生产入口**：`https://huc.shangshui.online/`  
**生产库**：`somtop_prod`  
**更新日期**：2026-12-15

当前生产是：

```text
SMS_PROVIDER=aliyun
SOMTOP_SMS_EXPOSE_CODE=false
ALIYUN_SMS_SIGN_NAME=广州利华上水
ALIYUN_SMS_TEMPLATE_CODE=SMS_512786417
```

临时测试码 `SOMTOP_SMS_FIXED_CODE=123456` 已于 2026-12-15 关闭。应用代码使用现有阿里云短信适配器，无需改业务代码；以后更换签名、模板或 AccessKey 时主要改服务器环境变量并做真实手机验收。

> 不要把 AccessKey、签名审核材料、真实手机号或验证码发到群聊/工单。生产密钥只保存在 ECS 的 `/etc/somtop/somtop.env`（root 0600）。

## 一、整体链路

```text
顾客打开 huc.shangshui.online
  → 输入手机号
  → 后端 SmsCodeService
  → AliyunSmsSender
  → 阿里云短信 SendSms
  → 顾客手机收到验证码
  → 顾客输入验证码
  → 后端校验 Redis 中的验证码
  → 顾客登录/注册
```

代码对应：

```text
server/src/main/java/com/somtop/modules/identity/application/AliyunSmsSender.java
server/src/main/java/com/somtop/modules/identity/application/SmsCodeService.java
```

启用条件：

```text
SMS_PROVIDER=aliyun
```

## 二、阿里云侧准备

### 2.1 开通短信服务

登录阿里云控制台，进入：

```text
短信服务 SMS
```

确认：

- 账号已完成实名认证；
- 短信服务已开通；
- 账户余额充足；
- 短信发送量/频率限制符合业务需要。

国内短信通常需要企业资质；签名和模板必须按阿里云要求提交审核。

### 2.2 创建短信签名

在：

```text
短信服务 → 国内消息 → 签名管理
```

创建签名，例如：

```text
广州听花酒馆
```

要求：

- 签名必须与实际业务主体/品牌一致；
- 审核通过后才能使用；
- 生产环境使用审核通过的签名原文。

最终记下：

```text
ALIYUN_SMS_SIGN_NAME=审核通过的签名
```

### 2.3 创建验证码模板

在：

```text
短信服务 → 国内消息 → 模板管理
```

创建“验证码”类型模板，例如：

```text
您的验证码为${code}，5分钟内有效，请勿泄露。
```

关键要求：

- 变量名必须是 `code`；
- 模板审核通过；
- 模板内容与代码发送参数一致。

代码发送的参数是：

```json
{"code":"123456"}
```

最终记下模板 Code，例如：

```text
SMS_123456789
```

对应环境变量：

```text
ALIYUN_SMS_TEMPLATE_CODE=SMS_123456789
```

### 2.4 创建 RAM 用户和 AccessKey（不要使用主账号 AccessKey）

#### 为什么不让应用使用主账号 AccessKey

阿里云主账号是账号的最高权限身份，能操作：

```text
ECS、域名、OSS、RDS、RAM、账单、短信、子账号、AccessKey……
```

如果服务器上的主账号 AccessKey 泄露，攻击者拿到的不是“能发短信的钥匙”，而是**整个阿里云账号的控制权**：可以创建/删除资源、改配置、创建新的 AccessKey、影响账单，损失远大于短信费用。

RAM 用户相当于“只允许发短信的专用工牌”：

```text
主账号：房子总钥匙（拥有全部资源）
RAM 用户：只开短信发送这一把抽屉的钥匙
```

应用只需要调用短信 SendSms，不需要管理 ECS、RAM、账单或短信签名。使用 RAM 用户后：

- 泄露时影响范围可控，攻击者无法操作 ECS/数据库/域名；
- 可以单独禁用、删除、轮换这个 RAM 用户的 AccessKey，不影响主账号；
- 阿里云审计能区分“应用发送”与“管理员操作”；
- 主账号可开启 MFA，减少控制台被登录的风险。

#### 创建 RAM 用户

在阿里云 RAM 控制台创建：

```text
RAM 用户：somtop-sms
访问方式：仅 OpenAPI 调用（编程访问）
```

不要给这个用户控制台登录权限；控制台管理由主账号/管理员完成。

#### 最小权限策略（推荐）

不要直接给 `AliyunDysmsFullAccess`。它允许管理签名、模板、查询和其他短信配置，应用并不需要。

建议自定义策略：

```json
{
  "Version": "1",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "dysms:SendSms"
      ],
      "Resource": "*"
    }
  ]
}
```

应用只使用 `SendSms`。如果需要运维查询发送记录，可以另外按需增加：

```text
dysms:QuerySendDetails
```

不要给应用：

```text
dysms:* 
AliyunDysmsFullAccess
RAM 管理权限
ECS/OSS/RDS 权限
主账号 AccessKey
```

如果为了临时跑通先用了 `AliyunDysmsFullAccess`，正式上线前应换回最小策略。

#### 创建 AccessKey 后

只保存一次：

```text
AccessKey ID
AccessKey Secret
```

只在配置服务器时写入 `/etc/somtop/somtop.env`；不要提交 Git、不要发聊天工具、不要写进前端。

主账号如有现存 AccessKey，建议在确认没有其他业务依赖后禁用/删除；主账号控制台本身应开启 MFA。

## 三、服务器配置

### 3.1 先备份环境文件

```bash
ssh shangshui
sudo cp /etc/somtop/somtop.env \
  /root/somtop.env.bak-$(date +%Y%m%d-%H%M%S)
```

### 3.2 修改生产环境

```bash
sudo vi /etc/somtop/somtop.env
```

将短信部分改为：

```text
SMS_PROVIDER=aliyun
SOMTOP_SMS_COOLDOWN_SECONDS=60
SOMTOP_SMS_EXPOSE_CODE=false

ALIYUN_SMS_ACCESS_KEY_ID=你的AccessKeyId
ALIYUN_SMS_ACCESS_KEY_SECRET=你的AccessKeySecret
ALIYUN_SMS_SIGN_NAME=审核通过的签名
ALIYUN_SMS_TEMPLATE_CODE=SMS_123456789
ALIYUN_SMS_REGION_ID=cn-hangzhou
```

注意：

- 生产环境不要设置 `SOMTOP_SMS_FIXED_CODE`；临时测试模式见 6.6 节历史记录，已于 2026-12-15 关闭；
- 不要设置 `SOMTOP_SMS_EXPOSE_CODE=true`；
- 不要在前端代码/仓库写密钥；
- `SMS_PROVIDER` 必须是 `aliyun`；
- 区域一般 `cn-hangzhou`，以短信服务控制台为准。

### 3.3 校验文件权限

```bash
sudo chown root:root /etc/somtop/somtop.env
sudo chmod 600 /etc/somtop/somtop.env
sudo ls -l /etc/somtop/somtop.env
```

### 3.4 重启后端

```bash
sudo systemctl restart somtop
sleep 5
curl -s http://127.0.0.1:8080/actuator/health
```

预期：

```text
{"status":"UP"}
```

### 3.5 检查配置是否正确加载

不要打印完整密钥。只看关键项：

```bash
sudo grep -E '^(SMS_PROVIDER|ALIYUN_SMS_SIGN_NAME|ALIYUN_SMS_TEMPLATE_CODE|ALIYUN_SMS_REGION_ID)=' \
  /etc/somtop/somtop.env
```

如果日志出现：

```text
阿里云短信配置不完整
```

说明 AccessKey、签名或模板有一项为空。

## 四、真实手机验收

### 4.1 先用一个内部手机号

不要拿真实顾客手机号做第一次测试。

打开：

```text
https://huc.shangshui.online/
```

操作：

1. 点「手机号登录 / 注册」；
2. 同意隐私提示；
3. 输入 11 位手机号；
4. 点「获取验证码」；
5. 等待真实短信；
6. 输入 6 位验证码；
7. 首次登录按页面设置昵称；
8. 进入顾客首页。

### 4.2 检查接口响应

浏览器开发者工具 → Network：

请求：

```text
POST /api/v1/customer/auth/sms
```

响应应该是：

```json
{"code":0,"message":"ok","data":{"sent":true}}
```

不应包含：

```text
debugCode
123456
```

### 4.3 检查日志

```bash
sudo journalctl -u somtop -n 100 | grep -i -E 'sms|aliyun|短信'
```

确认：

- 不出现明文验证码；
- 不出现 AccessKey；
- 失败时有可读错误。

### 4.4 顾客端完整链路验收

短信登录成功后，继续验证：

```text
选择门店
→ 首页
→ 比赛列表
→ 预约座位
→ 我的资产/游戏卡
→ 报名比赛
→ 酒水下单
```

注意：

- 报名需要游戏卡；没有卡时先通过管理端/POS 发放；
- 需要有未来可报名的比赛；
- 测试后确认是否保留测试顾客/订单。

## 四点五、当前生产接入状态

现场提供的 AccessKey 检查结果：

```text
身份：RAM 用户 jimmyhe
账户：1924993204407706
STS：GetCallerIdentity 成功
```

授权后已确认：

```text
SendSms 权限：已通过认证校验（非法手机号返回手机格式错误）
QuerySmsTemplate：成功
模板名称：星河
模板 Code：SMS_512786417
模板内容：您的注册码为：${code}，如非本人操作，请忽略本短信！
```

模板变量为 `code`，与当前 `AliyunSmsSender` 的 `TemplateParam={"code":...}` 一致。

2026-12-15 已切换为真实短信并完成内部测试号验证：

```text
POST /api/v1/customer/auth/sms → 200，sent=true，无 debugCode
阿里云 QuerySendDetails：SendStatus=3，ErrCode=DELIVERED
使用真实短信验证码调用 /api/v1/customer/auth/login → 200，登录成功
旧测试码 123456 调用登录 → 401，验证码错误或已过期
```

不要为了绕过权限直接改用主账号 AccessKey。

## 四点八、只有联通能收到、移动/电信收不到

如果真实短信出现“联通可达、移动/电信不可达”：

1. 在阿里云控制台查看签名 → 运营商报备结果；
2. 调用 `GetSmsSign` 查看 `SignIspRegisterDetailList`；
3. 关注各运营商的 `RegisterStatus` 和 `DETECTING`；
4. 查看 `QuerySendDetails` 回执：`PORT_NOT_REGISTERED`、`CONTENT_KEYWORD`、`INVALID_NUMBER`；
5. 不要改应用代码或切换主账号 AK；通常是运营商实名制报备未全部完成。

详细排查记录：[SMS_CARRIER_REPORTING_ISSUE_20261215.md](SMS_CARRIER_REPORTING_ISSUE_20261215.md)

## 五、阿里云常见错误

| 错误码/现象 | 常见原因 | 处理 |
|---|---|---|
| `isv.SMS_SIGNATURE_ILLEGAL` | 签名未审核、填错、主体不一致 | 检查 `ALIYUN_SMS_SIGN_NAME` 与审核通过签名完全一致 |
| `isv.SMS_TEMPLATE_ILLEGAL` | 模板未审核、Code 错误、变量不匹配 | 检查模板 Code 和 `${code}` |
| `isv.MOBILE_NUMBER_ILLEGAL` | 手机号格式错误 | 使用 11 位中国大陆手机号 |
| `isv.BUSINESS_LIMIT_CONTROL` | 触发阿里云频控 | 降低频率，检查是否有滥用 |
| `isv.AMOUNT_NOT_ENOUGH` | 余额不足 | 充值/套餐 |
| `NoPermission` | RAM 用户没有短信权限，或没有附加策略 | 给 RAM 用户绑定自定义策略 `dysms:SendSms`；模板查询还需 `dysms:QuerySmsTemplate` |
| `InvalidAccessKeyId` | AccessKey 错误/停用 | 检查 RAM 用户和 AccessKey |
| `SignatureDoesNotMatch` | Secret 错误 | 重新生成并更新 Secret |
| `阿里云短信配置不完整` | 环境变量为空 | 检查四项必填配置 |
| 前端收不到码但接口成功 | 手机拦截/运营商延迟/号码错误 | 等待、检查拦截、换内部号码 |
| 页面仍然没有验证码输入 | 浏览器缓存旧静态资源 | 强制刷新/清缓存/重新打开入口 |

## 六、生产安全与费用控制

当前应用只有按手机号的 60 秒频控：

```text
SOMTOP_SMS_COOLDOWN_SECONDS=60
```

正式对公网开放前，还需要补：

- 按 IP/设备的发送频控；
- 每日发送上限；
- 验证码错误次数限制；
- 费用告警；
- 短信签名/模板异常告警；
- 防止短信轰炸的风控措施。

原因：短信接口是公开接口，如果没有 IP 层限流，可能被恶意批量调用，产生费用和骚扰。

## 六点五、短信次数与顾客会话

短信不是每次扫码都发送。顾客登录成功后：

```text
访问令牌：约 30 分钟
刷新 Cookie：30 天（HttpOnly、Secure、SameSite=Lax）
页面拦截器：访问令牌过期时自动刷新
```

生产前端已支持在新标签页/重新打开浏览器时尝试用刷新 Cookie 恢复顾客会话，所以正常扫码复用已有登录，不会再调用 `/auth/sms`。

会重新发送短信的情况：

- 顾客主动退出；
- 30 天刷新 Cookie 到期；
- 清除站点 Cookie/换浏览器/无痕模式；
- 扫码打开的是与之前登录不同的浏览器；
- 浏览器禁止 Cookie。

如果业务发现短信量异常，应先检查：

1. 是否存在大量清 Cookie 或换浏览器；
2. `/auth/sms` 是否被批量请求；
3. 是否需要补 IP/设备级限流；
4. 是否需要增加短信费用告警。

## 六点六、历史：资质等待期临时测试码 123456（已关闭）

以下仅用于追溯 2026-12-14 至 2026-12-15 资质等待期的临时测试方案，**当前生产已关闭，禁止重新启用**。

当时生产临时启用：

```text
SMS_PROVIDER=log
SOMTOP_SMS_FIXED_CODE=123456
SOMTOP_SMS_EXPOSE_CODE=false
```

行为：

```text
顾客点“获取验证码” → 不发送真实短信，只写 Redis
顾客输入 123456 → 登录成功
```

注意：

1. 顾客仍然需要先点一次「获取验证码」，不会自动发短信；
2. 不会有真实短信费用；
3. 任何知道手机号的人都可以用 123456 登录该手机号对应的顾客账号，这是**临时测试后门**；
4. 只适合内部内部测试、短期使用，不要对外公开宣传；
5. 生产当前没有真实顾客资产；不要在测试期间导入真实顾客数据；
6. 测试手机号 `13800000000` 是本次验证用测试账号，可能处于待完善资料状态。

当时生产 env 备份：

```text
/root/somtop.env.bak-fixed-code-20261214-185959
```

### 关闭记录

2026-12-15 已执行：

```text
1. 删除 SOMTOP_SMS_FIXED_CODE=123456
2. 配置 SMS_PROVIDER=aliyun 和真实签名/模板/RAM AccessKey
3. 清理 Redis 中残留的 sms 验证码 key
4. 重启 somtop
5. 用内部测试号验证真实短信登录
6. 再次用 123456 登录，确认返回 401
```

不要在正式短信开通后保留 123456 配置，否则会形成长期账号接管风险。

## 七、回滚

如果短信接入失败，可以快速回到日志模式（顾客将无法收到真实验证码）：

```bash
sudo cp /etc/somtop/somtop.env /root/somtop.env.bak-before-sms-rollback
sudo vi /etc/somtop/somtop.env
```

改回：

```text
SMS_PROVIDER=log
```

不要重新加回 `SOMTOP_SMS_FIXED_CODE=123456`，除非只是短时应急测试；临时测试完成后必须立即删除。

然后：

```bash
sudo systemctl restart somtop
curl -s http://127.0.0.1:8080/actuator/health
```

回滚只影响短信发送；管理端、荷官端、平台端不受影响。

## 八、接入完成判定

- [ ] 阿里云签名审核通过
- [ ] 阿里云模板审核通过，变量为 `code`
- [ ] RAM AccessKey 已创建并限制权限
- [ ] `/etc/somtop/somtop.env` 已配置，权限 600
- [ ] `SMS_PROVIDER=aliyun`
- [ ] `SOMTOP_SMS_EXPOSE_CODE=false`
- [ ] 后端重启并健康
- [ ] 内部手机收到真实短信
- [ ] 接口响应无 debugCode
- [ ] 日志无明文验证码/AccessKey
- [ ] 顾客可登录/注册
- [ ] 顾客可预约/报名/使用游戏卡
- [ ] 完成一次受控顾客端验收

完成以上项目后，顾客端才可以从“内部可看”切换为“可对外使用”。
