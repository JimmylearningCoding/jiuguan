package com.somtop.modules.platform.application;

import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.modules.identity.api.dto.AuthDtos.PlatformLoginRequest;
import com.somtop.modules.platform.domain.PlatformUserEntity;
import com.somtop.modules.platform.infrastructure.PlatformUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlatformAuthServiceTest {
    @Mock PlatformUserMapper userMapper;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock PlatformAuditService auditService;
    PlatformAuthService service;

    @BeforeEach
    void setUp() {
        service = new PlatformAuthService(userMapper, passwordEncoder, jwtService, refreshTokenService, auditService);
    }

    @Test
    void platformCanLoginWithUsernameAndPasswordWithoutMfa() {
        PlatformUserEntity user = new PlatformUserEntity();
        user.id = 3L; user.username = "somtop_platform"; user.passwordHash = "hash";
        user.name = "生产平台管理员"; user.status = 1;
        when(userMapper.findForLogin("somtop_platform")).thenReturn(user);
        when(passwordEncoder.matches("Secret123", "hash")).thenReturn(true);
        when(jwtService.issue(eq("3"), eq(0L), eq(0L), eq("platform"), anySet())).thenReturn("access");
        when(refreshTokenService.issue(eq("3"), eq(0L), eq(0L), eq("platform"), any())).thenReturn("refresh");

        var result = service.login(new PlatformLoginRequest("somtop_platform", "Secret123"));

        assertEquals("access", result.accessToken());
        assertEquals("refresh", result.refreshToken());
        verify(auditService).record(eq(3L), eq("LOGIN"), eq("USER"), eq(3L), any());
    }

    @Test
    void platformStillRequiresCorrectPassword() {
        PlatformUserEntity user = new PlatformUserEntity();
        user.id = 3L; user.username = "somtop_platform"; user.passwordHash = "hash"; user.status = 1;
        when(userMapper.findForLogin("somtop_platform")).thenReturn(user);
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        assertThrows(BusinessException.class, () -> service.login(new PlatformLoginRequest("somtop_platform", "wrong")));
        verifyNoInteractions(jwtService, refreshTokenService, auditService);
    }
}
