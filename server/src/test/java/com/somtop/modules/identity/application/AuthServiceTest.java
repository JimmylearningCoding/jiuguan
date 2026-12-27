package com.somtop.modules.identity.application;

import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.domain.UserEntity;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.identity.infrastructure.UserMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.domain.TenantEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import com.somtop.modules.tenant.infrastructure.TenantMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock TenantMapper tenantMapper;
    @Mock UserMapper userMapper;
    @Mock MembershipMapper membershipMapper;
    @Mock StoreMapper storeMapper;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock AgreementService agreementService;
    @Mock AuditService auditService;
    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(tenantMapper, userMapper, membershipMapper, storeMapper, passwordEncoder,
                jwtService, refreshTokenService, agreementService, auditService);
    }

    @Test
    void switchStoreIssuesTokenWithTargetStorePermissions() {
        JwtUser principal = new JwtUser("7", 1L, 11L, "dealer", Set.of("dealer:battle"), null, "old-jti");
        UserEntity user = new UserEntity();
        user.id = 7L; user.tenantId = 1L; user.username = "dealer"; user.nickname = "荷官"; user.status = 1;
        MembershipView target = new MembershipView();
        target.storeId = 12L; target.roleKey = "MANAGER"; target.displayName = "店长";
        StoreEntity store = new StoreEntity();
        store.id = 12L; store.tenantId = 1L; store.name = "二店"; store.status = 1;
        TenantEntity tenant = new TenantEntity(); tenant.id = 1L; tenant.name = "SOMTOP";

        when(userMapper.findByIdIgnoreTenant(7L)).thenReturn(user);
        when(membershipMapper.listByUser(1L, 7L)).thenReturn(List.of(target));
        when(storeMapper.findByIdIgnoreTenant(12L)).thenReturn(store);
        when(membershipMapper.listPermissions(1L, 12L, 7L)).thenReturn(List.of("dealer:drink", "order:view"));
        when(jwtService.issue(eq("7"), eq(1L), eq(12L), eq("dealer"), anySet())).thenReturn("new-access");
        when(jwtService.accessTtlSeconds()).thenReturn(7200L);
        when(refreshTokenService.issue(eq("7"), eq(1L), eq(12L), eq("dealer"), any())).thenReturn("new-refresh");
        when(tenantMapper.findById(1L)).thenReturn(tenant);

        var result = service.switchStore(principal, 12L);

        assertEquals("new-access", result.accessToken());
        assertEquals(12L, result.response().user().get("storeId"));
        assertEquals("SOMTOP", result.response().tenant().get("brandName"));
        assertEquals(List.of("dealer:drink", "order:view"), result.response().permissions());
        verify(membershipMapper).listPermissions(1L, 12L, 7L);
        verify(jwtService).issue(eq("7"), eq(1L), eq(12L), eq("dealer"), argThat(p -> p.contains("dealer:drink") && !p.contains("dealer:battle")));
    }

    @Test
    void switchStoreRejectsMissingMembership() {
        JwtUser principal = new JwtUser("7", 1L, 11L, "dealer", Set.of("dealer:battle"), null, "old-jti");
        UserEntity user = new UserEntity(); user.id = 7L; user.tenantId = 1L; user.status = 1;
        when(userMapper.findByIdIgnoreTenant(7L)).thenReturn(user);
        when(membershipMapper.listByUser(1L, 7L)).thenReturn(List.of());

        assertThrows(BusinessException.class, () -> service.switchStore(principal, 12L));
        verifyNoInteractions(jwtService, refreshTokenService, auditService);
    }

    @Test
    void customerTokenCannotReadStaffIdentityEvenIfNumericIdMatches() {
        JwtUser customer = new JwtUser("7", 1L, 11L, "customer", Set.of("customer:self"), null, "jti");
        assertThrows(BusinessException.class, () -> service.me(customer));
        verifyNoInteractions(userMapper);
    }

    @Test
    void customerTokenCannotSwitchStaffStoreEvenIfNumericIdMatches() {
        JwtUser customer = new JwtUser("7", 1L, 11L, "customer", Set.of("customer:self"), null, "jti");
        assertThrows(BusinessException.class, () -> service.switchStore(customer, 12L));
        verifyNoInteractions(userMapper, jwtService);
    }
}
