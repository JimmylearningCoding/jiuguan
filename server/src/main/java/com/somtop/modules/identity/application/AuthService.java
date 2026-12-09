package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.api.dto.AuthDtos.*;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.domain.UserEntity;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.identity.infrastructure.UserMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.domain.TenantEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import com.somtop.modules.tenant.infrastructure.TenantMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

@Service
public class AuthService {
    public record SessionResult(String accessToken, long expiresIn, String refreshToken, LoginResponse response) {}

    private final TenantMapper tenantMapper;
    private final UserMapper userMapper;
    private final MembershipMapper membershipMapper;
    private final StoreMapper storeMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AgreementService agreementService;
    private final AuditService auditService;

    public AuthService(TenantMapper tenantMapper, UserMapper userMapper, MembershipMapper membershipMapper,
                       StoreMapper storeMapper, PasswordEncoder passwordEncoder, JwtService jwtService,
                       RefreshTokenService refreshTokenService, AgreementService agreementService,
                       AuditService auditService) {
        this.tenantMapper = tenantMapper;
        this.userMapper = userMapper;
        this.membershipMapper = membershipMapper;
        this.storeMapper = storeMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.agreementService = agreementService;
        this.auditService = auditService;
    }

    public SessionResult login(StaffLoginRequest req, HttpServletRequest http) {
        String tenantCode = req.tenantCode() == null || req.tenantCode().isBlank() ? "somtop" : req.tenantCode().trim();
        TenantEntity tenant = tenantMapper.findByCode(tenantCode);
        if (tenant == null || tenant.status == null || tenant.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "租户不存在或已停用");
        }
        if (tenant.expireAt != null && tenant.expireAt.isBefore(java.time.LocalDate.now())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "租户已到期");
        }
        UserEntity user = userMapper.findForLogin(tenant.id, req.username());
        if (user == null || user.status == null || user.status != 1
                || !passwordEncoder.matches(req.password(), user.passwordHash)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号或密码错误");
        }
        List<MembershipView> memberships = membershipMapper.listByUser(tenant.id, user.id);
        if (memberships.isEmpty()) throw new BusinessException(ErrorCode.FORBIDDEN, "账号未绑定任何门店");

        MembershipView selected = selectMembership(memberships, req.storeId());
        String audience = "dealer".equalsIgnoreCase(req.terminal()) ? "dealer" : "admin";
        if ("dealer".equals(audience) && memberships.stream().noneMatch(m -> "DEALER".equals(m.roleKey))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "该账号没有荷官角色");
        }
        List<String> permissions = membershipMapper.listPermissions(tenant.id, user.id);
        boolean signed = agreementService.isSigned(tenant.id, user.id);
        String access = jwtService.issue(user.id.toString(), tenant.id, selected.storeId, audience, new LinkedHashSet<>(permissions));
        String refresh = refreshTokenService.issue(user.id.toString(), tenant.id, selected.storeId, audience, Duration.ofDays(7));

        userMapper.touchLogin(user.id, http == null ? "" : http.getRemoteAddr());
        auditService.record(tenant.id, selected.storeId, user.id, "LOGIN", "USER", user.id, 0,
                Map.of("username", user.username, "audience", "admin"), "SUCCESS");

        return new SessionResult(access, jwtService.accessTtlSeconds(), refresh,
                new LoginResponse(access, jwtService.accessTtlSeconds(),
                        userMap(user, selected, audience), tenantMap(tenant), storeVOs(tenant.id, memberships),
                        permissions, signed));
    }

    public MeResponse me(JwtUser principal) {
        if (principal.actorId() != null) {
            TenantEntity tenant = tenantMapper.findById(principal.tenantId());
            StoreEntity store = storeMapper.findByIdIgnoreTenant(principal.storeId());
            Map<String, Object> user = Map.of("id", principal.actorId(), "username", "platform",
                    "displayName", "平台运营", "role", "SUPER_ADMIN", "audience", "admin");
            return new MeResponse(user, tenant == null ? Map.of() : tenantMap(tenant),
                    store == null ? List.of() : List.of(new StoreVO(store.id, store.name, store.address, store.status)),
                    List.of("*:*:*"), true, null);
        }
        Long userId = Long.parseLong(principal.userId());
        UserEntity user = userMapper.findByIdIgnoreTenant(userId);
        if (user == null || user.status == null || user.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        TenantEntity tenant = tenantMapper.findById(user.tenantId);
        List<MembershipView> memberships = membershipMapper.listByUser(user.tenantId, user.id);
        MembershipView selected = memberships.stream()
                .filter(m -> m.storeId.equals(principal.storeId())).findFirst()
                .orElse(memberships.isEmpty() ? null : memberships.get(0));
        List<String> permissions = membershipMapper.listPermissions(user.tenantId, user.id);
        return new MeResponse(userMap(user, selected, principal.audience()), tenant == null ? Map.of() : tenantMap(tenant),
                storeVOs(user.tenantId, memberships), permissions,
                agreementService.isSigned(user.tenantId, user.id), agreementService.vo(user.tenantId));
    }

    public SessionResult refresh(String token) {
        RefreshTokenService.Session session = refreshTokenService.consume(token);
        if (session == null) throw new BusinessException(ErrorCode.UNAUTHORIZED, "刷新令牌无效或已过期");
        Long userId = Long.parseLong(session.subject());
        UserEntity user = userMapper.findByIdIgnoreTenant(userId);
        if (user == null || user.status == null || user.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        List<MembershipView> memberships = membershipMapper.listByUser(user.tenantId, user.id);
        if (memberships.isEmpty()) throw new BusinessException(ErrorCode.FORBIDDEN, "账号未绑定任何门店");
        MembershipView selected = memberships.stream()
                .filter(m -> m.storeId.equals(session.storeId())).findFirst().orElse(memberships.get(0));
        List<String> permissions = membershipMapper.listPermissions(user.tenantId, user.id);
        String access = jwtService.issue(user.id.toString(), user.tenantId, selected.storeId, session.audience(), new LinkedHashSet<>(permissions));
        String refresh = refreshTokenService.issue(user.id.toString(), user.tenantId, selected.storeId, session.audience(), Duration.ofDays(7));
        TenantEntity tenant = tenantMapper.findById(user.tenantId);
        return new SessionResult(access, jwtService.accessTtlSeconds(), refresh,
                new LoginResponse(access, jwtService.accessTtlSeconds(), userMap(user, selected, session.audience()),
                        tenant == null ? Map.of() : tenantMap(tenant), storeVOs(user.tenantId, memberships),
                        permissions, agreementService.isSigned(user.tenantId, user.id)));
    }

    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    private MembershipView selectMembership(List<MembershipView> memberships, Long storeId) {
        if (storeId == null) return memberships.get(0);
        return memberships.stream().filter(m -> m.storeId.equals(storeId)).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN, "无权访问该门店"));
    }

    private List<StoreVO> storeVOs(Long tenantId, List<MembershipView> memberships) {
        Map<Long, StoreVO> result = new LinkedHashMap<>();
        for (MembershipView m : memberships) {
            StoreEntity store = storeMapper.findByIdIgnoreTenant(m.storeId);
            if (store != null && store.tenantId.equals(tenantId)) {
                result.putIfAbsent(store.id, new StoreVO(store.id, store.name, store.address, store.status));
            }
        }
        return new ArrayList<>(result.values());
    }

    private Map<String, Object> userMap(UserEntity user, MembershipView selected, String audience) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.id);
        map.put("username", user.username);
        map.put("nickname", user.nickname);
        map.put("phone", user.phone);
        map.put("displayName", selected == null ? user.nickname : selected.displayName);
        map.put("role", selected == null ? "" : selected.roleKey);
        map.put("audience", audience);
        return map;
    }

    private Map<String, Object> tenantMap(TenantEntity tenant) {
        return Map.of("id", tenant.id, "name", tenant.name, "expireAt", tenant.expireAt == null ? "" : tenant.expireAt.toString());
    }
}
