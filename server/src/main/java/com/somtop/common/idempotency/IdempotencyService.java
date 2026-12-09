package com.somtop.common.idempotency;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 简化版幂等骨架：生产实现应使用 SETNX + 业务表唯一键 + 首次响应缓存。
 */
@Service
public class IdempotencyService {
    private final StringRedisTemplate redis;
    public IdempotencyService(StringRedisTemplate redis) { this.redis = redis; }

    public boolean tryStart(String key) {
        Boolean ok = redis.opsForValue().setIfAbsent("idem:" + key, "PROCESSING", Duration.ofHours(24));
        return Boolean.TRUE.equals(ok);
    }
    public void success(String key) { redis.opsForValue().set("idem:" + key, "SUCCESS", Duration.ofHours(24)); }
    public void fail(String key) { redis.delete("idem:" + key); }
}
