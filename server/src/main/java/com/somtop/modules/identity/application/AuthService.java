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
        String tenantCode = req.tenantCode() == null || req.tenantCode().isBlank() ? "starriver" : req.tenantCode().trim();
        TenantEntity tenant = tenantMapper.findByCode(tenantCode);
        // 兼容旧版客户端/凭据中仍使用 somtop 登录码；迁移后正式登录码为 starriver。
        if (tenant == null && "somtop".equalsIgnoreCase(tenantCode)) tenant = tenantMapper.findByCode("starriver");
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
        List<String> permissions = membershipMapper.listPermissions(tenant.id, selected.storeId, user.id);
        if ("dealer".equals(audience) && permissions.stream().noneMatch(p -> p.startsWith("dealer:"))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "该账号在当前门店没有荷官端权限");
        }
        boolean signed = agreementService.isSigned(tenant.id, user.id);
        String access = jwtService.issue(user.id.toString(), tenant.id, selected.storeId, audience, new LinkedHashSet<>(permissions));
        String refresh = refreshTokenService.issue(user.id.toString(), tenant.id, selected.storeId, audience, Duration.ofDays(7));

        userMapper.touchLogin(user.id, http == null ? "" : http.getRemoteAddr());
        auditService.record(tenant.id, selected.storeId, user.id, "LOGIN", "USER", user.id, 0,
                Map.of("username", user.username, "audience", audience), "SUCCESS");

        return new SessionResult(access, jwtService.accessTtlSeconds(), refresh,
                new LoginResponse(access, jwtService.accessTtlSeconds(),
                        userMap(user, selected, audience), tenantMap(tenant), storeVOs(tenant.id, memberships),
                        permissions, signed));
    }

    public MeResponse me(JwtUser principal) {
        if (principal == null || (!"admin".equals(principal.audience()) && !"dealer".equals(principal.audience()))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前会话不是员工会话");
        }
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
        if (user == null || !user.tenantId.equals(principal.tenantId()) || user.status == null || user.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        TenantEntity tenant = tenantMapper.findById(user.tenantId);
        List<MembershipView> memberships = membershipMapper.listByUser(user.tenantId, user.id);
        MembershipView selected = selectMembership(memberships, principal.storeId());
        List<String> permissions = membershipMapper.listPermissions(user.tenantId, selected.storeId, user.id);
        return new MeResponse(userMap(user, selected, principal.audience()), tenant == null ? Map.of() : tenantMap(tenant),
                storeVOs(user.tenantId, memberships), permissions,
                agreementService.isSigned(user.tenantId, user.id), agreementService.vo(user.tenantId));
    }

    public SessionResult refresh(String token) {
        RefreshTokenService.Session session = refreshTokenService.consume(token);
        if (session == null) throw new BusinessException(ErrorCode.UNAUTHORIZED, "刷新令牌无效或已过期");
        if (!"admin".equals(session.audience()) && !"dealer".equals(session.audience())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "员工刷新令牌类型不正确");
        }
        Long userId = Long.parseLong(session.subject());
        UserEntity user = userMapper.findByIdIgnoreTenant(userId);
        if (user == null || !user.tenantId.equals(session.tenantId()) || user.status == null || user.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        List<MembershipView> memberships = membershipMapper.listByUser(user.tenantId, user.id);
        if (memberships.isEmpty()) throw new BusinessException(ErrorCode.FORBIDDEN, "账号未绑定任何门店");
        MembershipView selected = selectMembership(memberships, session.storeId());
        List<String> permissions = membershipMapper.listPermissions(user.tenantId, selected.storeId, user.id);
        if ("dealer".equals(session.audience()) && permissions.stream().noneMatch(p -> p.startsWith("dealer:"))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "该账号在当前门店没有荷官端权限");
        }
        String access = jwtService.issue(user.id.toString(), user.tenantId, selected.storeId, session.audience(), new LinkedHashSet<>(permissions));
        String refresh = refreshTokenService.issue(user.id.toString(), user.tenantId, selected.storeId, session.audience(), Duration.ofDays(7));
        TenantEntity tenant = tenantMapper.findById(user.tenantId);
        return new SessionResult(access, jwtService.accessTtlSeconds(), refresh,
                new LoginResponse(access, jwtService.accessTtlSeconds(), userMap(user, selected, session.audience()),
                        tenant == null ? Map.of() : tenantMap(tenant), storeVOs(user.tenantId, memberships),
                        permissions, agreementService.isSigned(user.tenantId, user.id)));
    }

    public SessionResult switchStore(JwtUser principal, Long storeId) {
        if (principal == null || principal.actorId() != null
                || (!"admin".equals(principal.audience()) && !"dealer".equals(principal.audience()))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前会话不能切换门店");
        }
        Long userId = Long.parseLong(principal.userId());
        UserEntity user = userMapper.findByIdIgnoreTenant(userId);
        if (user == null || !user.tenantId.equals(principal.tenantId()) || user.status == null || user.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        List<MembershipView> memberships = membershipMapper.listByUser(user.tenantId, user.id);
        MembershipView selected = selectMembership(memberships, storeId);
        List<String> permissions = membershipMapper.listPermissions(user.tenantId, selected.storeId, user.id);
        if ("dealer".equals(principal.audience()) && permissions.stream().noneMatch(p -> p.startsWith("dealer:"))) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "该账号在目标门店没有荷官端权限");
        }
        String access = jwtService.issue(user.id.toString(), user.tenantId, selected.storeId,
                principal.audience(), new LinkedHashSet<>(permissions));
        String refresh = refreshTokenService.issue(user.id.toString(), user.tenantId, selected.storeId,
                principal.audience(), Duration.ofDays(7));
        TenantEntity tenant = tenantMapper.findById(user.tenantId);
        auditService.record(user.tenantId, selected.storeId, user.id, "STORE_SWITCH", "STORE", selected.storeId, 0,
                Map.of("fromStoreId", principal.storeId(), "audience", principal.audience()), "SUCCESS");
        return new SessionResult(access, jwtService.accessTtlSeconds(), refresh,
                new LoginResponse(access, jwtService.accessTtlSeconds(), userMap(user, selected, principal.audience()),
                        tenant == null ? Map.of() : tenantMap(tenant), storeVOs(user.tenantId, memberships),
                        permissions, agreementService.isSigned(user.tenantId, user.id)));
    }

    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    private MembershipView selectMembership(List<MembershipView> memberships, Long storeId) {
        MembershipView selected = storeId == null ? memberships.stream().findFirst().orElse(null) : memberships.stream()
                .filter(m -> m.storeId.equals(storeId)).findFirst().orElse(null);
        if (selected == null) throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该门店");
        StoreEntity store = storeMapper.findByIdIgnoreTenant(selected.storeId);
        if (store == null || store.status == null || store.status == 0) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "门店不存在或已停业");
        }
        return selected;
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
        map.put("storeId", selected == null ? null : selected.storeId);
        map.put("role", selected == null ? "" : selected.roleKey);
        map.put("audience", audience);
        return map;
    }

    private Map<String, Object> tenantMap(TenantEntity tenant) {
        String brandName = tenant.brandName == null || tenant.brandName.isBlank() ? tenant.name : tenant.brandName;
        return Map.of("id", tenant.id, "name", tenant.name, "brandName", brandName == null ? "" : brandName,
                "expireAt", tenant.expireAt == null ? "" : tenant.expireAt.toString());
    }
}
