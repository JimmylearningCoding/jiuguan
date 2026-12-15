# 平台 MFA 暂时关闭记录

**日期**：2026-12-15  
**范围**：平台运营端登录  
**决定**：当前线上暂时不要求 MFA/TOTP，后续再评估是否恢复。

## 一、已移除的登录逻辑

### 1. 平台后端

`PlatformAuthService.login` 不再调用 `TotpService.verify`。

当前只校验：

```text
平台账号是否存在
账号是否启用
密码是否正确
```

登录成功后仍签发：

```text
audience = platform
permissions = *:*:*
刷新 Cookie 8 小时
平台审计 LOGIN 记录
```

### 2. 平台登录接口

`PlatformLoginRequest` 不再包含 `mfaCode`。

旧客户端如果仍然提交 `mfaCode`，后端忽略该字段，登录不再要求 TOTP；已实际验证旧请求带任意 `mfaCode` 仍可登录。

### 3. 平台运营端界面

登录页已移除 MFA 输入框，当前只需要：

```text
账号
密码
```

### 4. 平台前端 API 封装

`login()` 不再传递 `mfaCode` 参数。

## 二、保留但不启用的内容

为了避免以后恢复时重新设计数据和密钥，以下内容没有删除：

```text
TotpService 实现类
pf_user.mfa_secret
id_user.mfa_secret
application-local.yml 的 MFA 配置
/home/admin/somtop-prod-credentials.txt 中的 MFA secret/URI
```

它们目前不会参与平台登录校验。

## 三、验证记录

### 后端测试

```text
完整后端测试：102 个通过
```

新增平台登录测试：

```text
正确密码 + 无 MFA → 登录成功
错误密码 + 无 MFA → 登录失败
```

### 生产 API

```text
somtop_platform + 正确密码，无 mfaCode → 200，签发 Token
somtop_platform + 错误密码 → 401 账号或密码错误
旧客户端附带 mfaCode=000000 → 200，MFA 字段被忽略
```

### 平台 UI

```text
登录页字段：只显示“账号”“密码”
不再显示 MFA 输入框
输入账号密码 → 进入平台运营看板
右上角显示“生产平台管理员”
```

## 四、当前安全影响

平台账号仍然拥有：

```text
*:*:*
```

且是跨租户控制面账号。现在 MFA 关闭后，平台账号只靠密码保护。建议：

```text
使用足够强的独立密码
限制平台端公网访问或增加 IP 白名单
平台登录失败日志/告警
不在多人环境共享平台账号
后续恢复 MFA
```

当前生产启用平台账号：

```text
somtop_platform
```

`hzmm` 仍是停用状态。

## 五、后续恢复 MFA 的步骤

1. 恢复 `PlatformLoginRequest` 的 `mfaCode` 字段。
2. 恢复 `PlatformAuthService` 的 `TotpService` 校验。
3. 平台登录页恢复 MFA 输入框。
4. 更新 API 客户端和平台登录调用。
5. 恢复 P8 MFA 验收；
6. 使用凭据文件里的 MFA secret/URI 重新绑定认证器。
