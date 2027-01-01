package com.somtop.modules.identity.application;

import com.somtop.common.exception.BusinessException;
import com.somtop.common.sms.SmsSender;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class SmsCodeServiceTest {
    @Test
    void sendCodeIsLimitedToOncePerMinute() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked") ValueOperations<String, String> values = mock(ValueOperations.class);
        SmsSender sender = mock(SmsSender.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(eq("sms:cooldown:phone:13800000000"), eq("1"), eq(Duration.ofSeconds(60)))).thenReturn(true, false);
        SmsCodeService service = new SmsCodeService(redis, "123456", true, 0, sender);

        assertEquals("123456", service.send(1L, "13800000000"));
        assertThrows(BusinessException.class, () -> service.send(2L, "13800000000"));
        verify(sender, times(1)).send("13800000000", "123456");
    }
}
