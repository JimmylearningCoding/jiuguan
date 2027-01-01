package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.sms.SmsSender;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import org.springframework.data.redis.core.script.DefaultRedisScript;

@Service
public class SmsCodeService {
    private static final DefaultRedisScript<Long> VERIFY = new DefaultRedisScript<>("""
            local code = redis.call('GET', KEYS[1])
            if not code then return 0 end
            if code == ARGV[1] then
                redis.call('DEL', KEYS[1], KEYS[2])
                return 1
            end
            local attempts = redis.call('INCR', KEYS[2])
            if attempts == 1 then redis.call('EXPIRE', KEYS[2], 300) end
            if attempts >= 5 then redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);
    private static final DefaultRedisScript<Long> DISCARD = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);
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
        this.cooldownSeconds = Math.max(60, cooldownSeconds);
        this.smsSender = smsSender;
    }

    public String send(Long tenantId, String phone) {
        return sendToKey(key(tenantId, phone), phone);
    }

    public String sendConfirmation(Long tenantId, Long customerId, String phone) {
        return sendToKey(confirmationKey(tenantId, customerId, phone), phone);
    }

    private String sendToKey(String key, String phone) {
        Boolean allowed = redis.opsForValue().setIfAbsent(cooldownKey(phone), "1", Duration.ofSeconds(cooldownSeconds));
        if (!Boolean.TRUE.equals(allowed)) {
            Long remaining = redis.getExpire(cooldownKey(phone));
            throw new BusinessException(ErrorCode.RATE_LIMITED, "请 " + (remaining != null && remaining > 0 ? remaining : 1) + " 秒后重发短信验证码");
        }
        String code = fixedCode == null || fixedCode.isBlank()
                ? String.format(java.util.Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000)) : fixedCode;
        try {
            redis.opsForValue().set(key, code, Duration.ofMinutes(5));
            smsSender.send(phone, code);
            return exposeCode ? code : null;
        } catch (RuntimeException e) {
            // A provider timeout can still mean delivery. Keep the cooldown.
            redis.execute(DISCARD, List.of(key), code);
            throw e;
        }
    }

    public boolean verify(Long tenantId, String phone, String code) {
        return verifyKey(key(tenantId, phone), code);
    }

    public boolean verifyConfirmation(Long tenantId, Long customerId, String phone, String code) {
        return verifyKey(confirmationKey(tenantId, customerId, phone), code);
    }

    private String confirmationKey(Long tenantId, Long customerId, String phone) {
        return "sms:confirm:" + tenantId + ":" + customerId + ":" + phone;
    }

    private boolean verifyKey(String key, String code) {
        if (code == null || code.isBlank()) return false;
        return Long.valueOf(1).equals(redis.execute(VERIFY, List.of(key, key + ":failures"), code));
    }

    private String key(Long tenantId, String phone) { return "sms:" + tenantId + ":" + phone; }
    private String cooldownKey(String phone) { return "sms:cooldown:phone:" + phone; }
}
