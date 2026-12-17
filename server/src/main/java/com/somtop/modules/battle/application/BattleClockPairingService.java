package com.somtop.modules.battle.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

@Service
public class BattleClockPairingService {
    public record Pairing(String code, long expiresInSeconds) {}
    private static final Duration VALIDITY = Duration.ofMinutes(3);
    private static final String PREFIX = "somtop:clock-display:pair:";
    private static final DefaultRedisScript<Long> CLAIM_BUDGET = new DefaultRedisScript<>("""
            for i,key in ipairs(KEYS) do
              if tonumber(redis.call('GET',key) or '0') >= tonumber(ARGV[i]) then return 0 end
            end
            for _,key in ipairs(KEYS) do
              if redis.call('INCR',key) == 1 then redis.call('EXPIRE',key,60) end
            end
            return 1
            """, Long.class);

    private final BattleClockDisplayService displays;
    private final StringRedisTemplate redis;
    private final SecureRandom random = new SecureRandom();

    public BattleClockPairingService(BattleClockDisplayService displays, StringRedisTemplate redis) {
        this.displays = displays;
        this.redis = redis;
    }

    public Pairing issue(long roomId) {
        String token = displays.link(roomId, false);
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(PREFIX + "issue:" + roomId, "1", Duration.ofSeconds(5)))) {
            throw new BusinessException(ErrorCode.RATE_LIMITED, "请稍等几秒再生成配对码");
        }
        for (int attempt = 0; attempt < 10; attempt++) {
            String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(PREFIX + "code:" + code, token, VALIDITY))) {
                return new Pairing(code, VALIDITY.toSeconds());
            }
        }
        throw new BusinessException(ErrorCode.FEATURE_OFFLINE, "暂时无法生成配对码，请重试");
    }

    public String claim(String code, String remoteAddress) {
        if (code == null || !code.matches("[0-9]{6}")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入六位配对码");
        }
        Long allowed = redis.execute(CLAIM_BUDGET,
                List.of(PREFIX + "attempts", PREFIX + "address:" + remoteAddress), "60", "12");
        if (!Long.valueOf(1).equals(allowed)) {
            throw new BusinessException(ErrorCode.RATE_LIMITED, "尝试次数过多，请一分钟后再试");
        }
        String token = redis.opsForValue().getAndDelete(PREFIX + "code:" + code);
        if (token == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "配对码无效、已使用或已过期");
        }
        displays.snapshot(token);
        return token;
    }
}
