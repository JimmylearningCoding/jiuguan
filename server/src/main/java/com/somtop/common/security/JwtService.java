package com.somtop.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class JwtService {
    private final SecretKey key;
    private final long accessTtlSeconds;

    public JwtService(@Value("${somtop.jwt.secret}") String secret,
                      @Value("${somtop.jwt.access-ttl:7200}") long accessTtlSeconds) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTtlSeconds = accessTtlSeconds;
    }

    public long accessTtlSeconds() { return accessTtlSeconds; }

    public String issue(String userId, Long tenantId, Long storeId, String audience, Set<String> permissions) {
        return issue(userId, tenantId, storeId, audience, permissions, null);
    }

    public String issue(String userId, Long tenantId, Long storeId, String audience, Set<String> permissions, Long actorId) {
        return issue(userId, tenantId, storeId, audience, permissions, actorId, accessTtlSeconds);
    }

    public String issue(String userId, Long tenantId, Long storeId, String audience, Set<String> permissions, Long actorId, long ttlSeconds) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId)
                .audience().add(audience).and()
                .claim("tid", tenantId)
                .claim("sid", storeId)
                .claim("perms", List.copyOf(permissions))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(key);
        if (actorId != null) builder.claim("act", actorId);
        return builder.compact();
    }

    private static Long numberToLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    public JwtUser parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        List<?> perms = claims.get("perms", List.class);
        Set<String> permissions = perms == null ? Set.of() : perms.stream().map(String::valueOf).collect(java.util.stream.Collectors.toSet());
        return new JwtUser(
                claims.getSubject(),
                numberToLong(claims.get("tid")),
                numberToLong(claims.get("sid")),
                claims.getAudience().stream().findFirst().orElse(""),
                permissions,
                numberToLong(claims.get("act")),
                claims.getId()
        );
    }
}
