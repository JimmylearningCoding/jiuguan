package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.sms.SmsSender;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;

@Service
public class SmsCodeService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final StringRedisTemplate redis;
    private final String fixedCode;
    private final boolean exposeCode;
    private final SmsSender smsSender;
    private final int cooldownSeconds;

    public SmsCodeService(StringRedisTemplate redis,
                          @Value("${somtop.sms.fixed-code:}") String fixedCode,
                          @Value("${somtop.sms.expose-code:false}") boolean exposeCode,
                          @Value("${somtop.sms.cooldown-seconds:60}") int cooldownSeconds,
                          SmsSender smsSender) {
        this.redis = redis;
        this.fixedCode = fixedCode;
        this.exposeCode = exposeCode;
        this.cooldownSeconds = cooldownSeconds;
        this.smsSender = smsSender;
    }

    public String send(Long tenantId, String phone) {
        if (cooldownSeconds > 0) {
            Boolean allowed = redis.opsForValue().setIfAbsent(cooldownKey(tenantId, phone), "1", Duration.ofSeconds(cooldownSeconds));
            if (!Boolean.TRUE.equals(allowed)) {
                throw new BusinessException(ErrorCode.RATE_LIMITED, "验证码已发送，请 " + cooldownSeconds + " 秒后再试");
            }
        }
        String code = fixedCode == null || fixedCode.isBlank()
                ? String.format("%06d", RANDOM.nextInt(1_000_000)) : fixedCode;
        try {
            redis.opsForValue().set(key(tenantId, phone), code, Duration.ofMinutes(5));
            smsSender.send(phone, code);
            return exposeCode ? code : null;
        } catch (RuntimeException e) {
            if (cooldownSeconds > 0) redis.delete(cooldownKey(tenantId, phone));
            throw e;
        }
    }

    public boolean verify(Long tenantId, String phone, String code) {
        if (code == null || code.isBlank()) return false;
        String saved = redis.opsForValue().get(key(tenantId, phone));
        if (saved == null || !saved.equals(code)) return false;
        redis.delete(key(tenantId, phone));
        return true;
    }

    private String key(Long tenantId, String phone) { return "sms:" + tenantId + ":" + phone; }
    private String cooldownKey(Long tenantId, String phone) { return "sms:cooldown:" + tenantId + ":" + phone; }
}
