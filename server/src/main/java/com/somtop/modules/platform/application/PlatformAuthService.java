package com.somtop.modules.platform.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.modules.identity.api.dto.AuthDtos.PlatformLoginRequest;
import com.somtop.modules.platform.domain.PlatformUserEntity;
import com.somtop.modules.platform.infrastructure.PlatformUserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

@Service
public class PlatformAuthService {
    public record SessionResult(String accessToken, long expiresIn, String refreshToken, Map<String, Object> user) {}

    private final PlatformUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final PlatformAuditService auditService;

    public PlatformAuthService(PlatformUserMapper userMapper, PasswordEncoder passwordEncoder,
                               JwtService jwtService, RefreshTokenService refreshTokenService, PlatformAuditService auditService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
    }

    public SessionResult login(PlatformLoginRequest req) {
        PlatformUserEntity user = userMapper.findForLogin(req.username());
        if (user == null || user.status == null || user.status != 1
                || !passwordEncoder.matches(req.password(), user.passwordHash)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号或密码错误");
        }
        String access = jwtService.issue(user.id.toString(), 0L, 0L, "platform", Set.of("*:*:*"));
        String refresh = refreshTokenService.issue(user.id.toString(), 0L, 0L, "platform", Duration.ofHours(8));
        userMapper.touchLogin(user.id);
        auditService.record(user.id, "LOGIN", "USER", user.id, Map.of("username", user.username));
        return new SessionResult(access, jwtService.accessTtlSeconds(), refresh, userMap(user));
    }

    public SessionResult refresh(String token) {
        RefreshTokenService.Session session = refreshTokenService.consume(token);
        if (session == null || !"platform".equals(session.audience())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "刷新令牌无效或已过期");
        }
        PlatformUserEntity user = userMapper.selectById(Long.parseLong(session.subject()));
        if (user == null || user.status == null || user.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        String access = jwtService.issue(user.id.toString(), 0L, 0L, "platform", Set.of("*:*:*"));
        String refresh = refreshTokenService.issue(user.id.toString(), 0L, 0L, "platform", Duration.ofHours(8));
        return new SessionResult(access, jwtService.accessTtlSeconds(), refresh, userMap(user));
    }

    public Map<String, Object> me(JwtUser principal) {
        PlatformUserEntity user = userMapper.selectById(Long.parseLong(principal.userId()));
        if (user == null || user.status == null || user.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        return userMap(user);
    }

    public void logout(String token) { refreshTokenService.revoke(token); }

    private Map<String, Object> userMap(PlatformUserEntity user) {
        return Map.of("id", user.id, "username", user.username, "displayName", user.name,
                "role", "SUPER_ADMIN", "audience", "platform");
    }
}
