package com.somtop.modules.identity.application;

import com.somtop.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class SmsCaptchaTest {
    static { System.setProperty("java.awt.headless", "true"); }
    final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    final ValueOperations<String,String> values = mock(ValueOperations.class);
    final SmsCaptcha service = new SmsCaptcha(redis);
    final String phone = "13800000000";

    @Test void pngWithTwoMinuteLifetimeAndSingleConsumption() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        when(redis.execute(any(RedisScript.class),anyList())).thenReturn(1L);
        var challenge = service.issue(11L,phone);
        assertTrue(challenge.image().startsWith("data:image/png;base64,"));
        var image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(challenge.image().split(",")[1])));
        assertEquals(240,image.getWidth());
        assertEquals(92,image.getHeight());
        String key = "sms:image:" + challenge.id();
        var value = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq(key),value.capture(),eq(Duration.ofMinutes(2)));
        String answer = value.getValue().split(":")[2];
        assertTrue(answer.matches("[0-9]{4}"));
        when(values.getAndDelete(key)).thenReturn(value.getValue()).thenReturn(null);
        service.consume(11L,phone,challenge.id(),answer);
        assertThrows(BusinessException.class, () -> service.consume(11L,phone,challenge.id(),answer));
    }

    @Test void rejectsWrongAnswerExpiredAndDifferentPhoneOrStore() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.getAndDelete("sms:image:id")).thenReturn("11:" + phone + ":0123");
        assertThrows(BusinessException.class, () -> service.consume(11L,phone,"id","0000"));
        assertThrows(BusinessException.class, () -> service.consume(12L,phone,"id","0123"));
        assertThrows(BusinessException.class, () -> service.consume(11L,"13900000000","id","0123"));
        assertThrows(BusinessException.class, () -> service.consume(11L,phone,"expired","0123"));
    }

    @Test void rateLimitIsCheckedBeforeImageGeneration() {
        when(redis.execute(any(RedisScript.class),anyList())).thenReturn(13L);
        assertThrows(BusinessException.class, () -> service.issue(11L,phone));
        verify(redis,never()).opsForValue();
    }
}
