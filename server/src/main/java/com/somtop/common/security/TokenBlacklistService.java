package com.somtop.common.security;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class TokenBlacklistService {
    private final StringRedisTemplate redis;
    private final JwtService jwtService;

    public TokenBlacklistService(StringRedisTemplate redis, JwtService jwtService) {
        this.redis = redis;
        this.jwtService = jwtService;
    }

    public void revoke(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) return;
        try {
            JwtUser user = jwtService.parse(accessToken);
            if (user.jti() != null) redis.opsForValue().set(key(user.jti()), "1", Duration.ofHours(2));
        } catch (Exception ignored) {
            // 过期/非法 Token 无需拉黑
        }
    }

    public boolean isRevoked(String jti) {
        return jti != null && Boolean.TRUE.equals(redis.hasKey(key(jti)));
    }

    private String key(String jti) { return "auth:blacklist:" + jti; }
}
