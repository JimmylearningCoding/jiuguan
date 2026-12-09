package com.somtop.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

@Service
public class RefreshTokenService {
    public record Session(String subject, Long tenantId, Long storeId, String audience) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public RefreshTokenService(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public String issue(String subject, Long tenantId, Long storeId, String audience, Duration ttl) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try {
            String json = objectMapper.writeValueAsString(new Session(subject, tenantId, storeId, audience));
            redis.opsForValue().set(key(token), json, ttl);
        } catch (Exception e) {
            throw new IllegalStateException("cannot issue refresh token", e);
        }
        return token;
    }

    public Session consume(String token) {
        if (token == null || token.isBlank()) return null;
        String key = key(token);
        String json = redis.opsForValue().get(key);
        if (json == null) return null;
        redis.delete(key);
        try { return objectMapper.readValue(json, Session.class); }
        catch (Exception e) { return null; }
    }

    public void revoke(String token) {
        if (token != null && !token.isBlank()) redis.delete(key(token));
    }

    private String key(String token) { return "auth:refresh:" + token; }
}
