package com.somtop.config;

import com.somtop.common.security.JwtUser;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class TenantContextFilterTest {
    @AfterEach
    void clearContext() { SecurityContextHolder.clearContext(); }

    @Test
    void dealerCannotOverrideTokenStoreWithHeaderEvenWhenMembershipExists() throws Exception {
        MembershipMapper memberships = mock(MembershipMapper.class);
        StoreMapper stores = mock(StoreMapper.class);
        TenantContextFilter filter = new TenantContextFilter(memberships, stores);
        JwtUser user = new JwtUser("3", 1L, 11L, "dealer", Set.of("dealer:battle"), null, "jti");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Set.of()));
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        StoreEntity target = new StoreEntity(); target.id = 12L; target.tenantId = 1L; target.status = 1;
        StringWriter body = new StringWriter();
        when(request.getRequestURI()).thenReturn("/api/v1/auth/me");
        when(request.getHeader("X-Store-Id")).thenReturn("12");
        when(stores.findByIdIgnoreTenant(12L)).thenReturn(target);
        when(response.getWriter()).thenReturn(new PrintWriter(body));

        filter.doFilter(request, response, chain);

        verify(response).setStatus(403);
        verify(chain, never()).doFilter(request, response);
        verify(memberships, never()).countMembership(any(), any(), any());
        assertTrue(body.toString().contains("switch-store"));
    }
}
