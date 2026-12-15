# 阿里云短信只有联通可达问题排查记录

**日期**：2026-12-15  
**环境**：阿里云生产（`somtop_prod`）  
**短信接入**：

```text
SMS_PROVIDER=aliyun
签名：广州利华上水
模板：SMS_512786417（星河）
模板变量：code
```

## 一、现象

真实短信切换后：

```text
联通测试号：可以收到并登录
移动测试号：收不到
电信测试号：反馈收不到
```

这不是应用根据运营商做了限制；后端对手机号没有运营商分支。

## 二、现场证据

### 2.1 阿里云签名报备状态

通过阿里云 `GetSmsSign` 查询当前签名：

```text
SignStatus = 1
RegisterResult = -1（已废弃字段，以运营商明细为准）

mobile    RegisterStatus=1  Reason=DETECTING  OperatorCompleteTime=2026-12-15 16:22:58
unicom    RegisterStatus=1  Reason=DETECTING  OperatorCompleteTime=2026-12-15 07:08:30
telecom   RegisterStatus=1  Reason=DETECTING  OperatorCompleteTime=2026-12-15 14:12:25
```

按阿里云 `GetSmsSign` 文档：

```text
RegisterStatus=1：已报备待验证
Reason=DETECTING：未发起探测或探测中
```

也就是说，签名已经提交运营商报备，但**移动、电信通道仍在报备/待验证**。联通通道已能送达，所以表现为“只有联通可行”。

### 2.2 阿里云发送回执

查询移动测试号的发送回执：

```text
SendStatus=2
ErrCode=PORT_NOT_REGISTERED
ErrCode=CONTENT_KEYWORD
ErrCode=INVALID_NUMBER
```

其中：

- `PORT_NOT_REGISTERED`：当前使用端口号尚未完成企业实名制报备流程，部分运营商网关会拦截；
- `CONTENT_KEYWORD`：内容/签名报备导致的运营商拦截，阿里云说明该错误也可能由签名实名报备未完成导致；
- `INVALID_NUMBER`：接收号码状态异常或号码格式问题（关机/停机/空号/不在服务区等）。

联通测试号的回执为：

```text
SendStatus=3
ErrCode=DELIVERED
```

即真实短信已送达。

## 三、根因结论

当前不是代码或 AccessKey 配置错误，而是：

```text
短信签名实名制报备尚未在移动/电信所有通道完成
```

阿里云官方说明：

```text
运营商实名报备流程平均需要 5-7 个工作日，
部分运营商需要 7-10 个工作日；
控制台显示“已报备待验证”不代表全部通道完成，
仍有通道可能在报备中，发送会继续失败并返回 PORT_NOT_REGISTERED。
```

所以：

```text
联通已报备/已可达
移动、电信仍在报备/待验证
```

应用侧不需要为运营商切换代码，也不应该改成主账号 AccessKey。

## 四、建议处理

1. 登录阿里云短信服务控制台：
   - 短信服务 → 国内消息 → 签名管理 → 广州利华上水 → 运营商报备结果；
   - 查看移动、电信是否仍为“已报备待验证/报备中”。
2. 继续按阿里云建议“少量多次”向三网号码发送验证码做真实探测；
   - 不要短时间高频重试，避免触发 `BUSINESS_LIMIT_CONTROL`；
   - 不建议在移动/电信未完成报备时批量群发。
3. 等待运营商报备完成：
   - 通常 5-7 个工作日；
   - 部分 7-10 个工作日；
   - 超过 7-10 个工作日仍失败，带签名 Code、发送时间、RequestId 和 `PORT_NOT_REGISTERED`/`CONTENT_KEYWORD` 打开阿里云工单。
4. 如果运营商报备完成、`RegisterStatus=3` 或 `DETECT_SUCCESS` 后移动仍返回 `CONTENT_KEYWORD`，再修改模板文案并重新提交模板审核。
5. 电信测试可以提供一个有效电信 11 位测试号，再通过 `QuerySendDetails` 查看具体回执。

## 五、当前不影响

```text
阿里云短信接口已通
AccessKey/RAM 权限正常
签名/模板已审核
模板变量 code 正确
联通真实短信登录正常
生产 123456 已关闭
```

管理端、荷官端、平台端不受影响。顾客端可继续用联通测试号验证登录；移动/电信需等待报备完成后再做完整验收。
