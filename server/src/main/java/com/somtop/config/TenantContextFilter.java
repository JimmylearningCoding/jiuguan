package com.somtop.config;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.security.JwtUser;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 解析租户/门店上下文；平台 Token 不允许直接进门店接口。
 * 管理后台可用 X-Store-Id 切店，但必须存在有效 membership；荷官/顾客必须走换店重签发接口；
 * 超级管理员 impersonate Token 带 act claim，可进任意门店，操作需审计。
 */
@Component
public class TenantContextFilter extends OncePerRequestFilter {
    private final MembershipMapper membershipMapper;
    private final StoreMapper storeMapper;

    public TenantContextFilter(MembershipMapper membershipMapper, StoreMapper storeMapper) {
        this.membershipMapper = membershipMapper;
        this.storeMapper = storeMapper;
    }

    private static void deny(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + (status == 400 ? 40001 : 40301) + ",\"message\":\"" + message + "\",\"data\":null}");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof JwtUser user) {
            String uri = request.getRequestURI();
            if ("platform".equals(user.audience()) && !uri.startsWith("/api/platform")) {
                deny(response, HttpServletResponse.SC_FORBIDDEN, "platform token cannot access store api");
                return;
            }
            if (!"platform".equals(user.audience()) && uri.startsWith("/api/platform")) {
                deny(response, HttpServletResponse.SC_FORBIDDEN, "store token cannot access platform api");
                return;
            }

            Long storeId = user.storeId();
            String header = request.getHeader("X-Store-Id");
            if (header != null && !header.isBlank()) {
                try {
                    storeId = Long.parseLong(header);
                } catch (NumberFormatException e) {
                    deny(response, HttpServletResponse.SC_BAD_REQUEST, "invalid X-Store-Id");
                    return;
                }
            }

            if (storeId != null && storeId > 0) {
                StoreEntity store = storeMapper.findByIdIgnoreTenant(storeId);
                if (store == null || !store.tenantId.equals(user.tenantId())) {
                    deny(response, HttpServletResponse.SC_FORBIDDEN, "store not found in tenant");
                    return;
                }
                boolean impersonated = user.actorId() != null;
                boolean customer = "customer".equals(user.audience());
                boolean dealer = "dealer".equals(user.audience());
                if ((customer || dealer) && !storeId.equals(user.storeId())) {
                    deny(response, HttpServletResponse.SC_FORBIDDEN,
                            customer ? "customer must use switch-store endpoint" : "dealer must use switch-store endpoint");
                    return;
                }
                if (!impersonated && !customer
                        && membershipMapper.countMembership(user.tenantId(), storeId, Long.parseLong(user.userId())) == 0) {
                    deny(response, HttpServletResponse.SC_FORBIDDEN, "no membership for store");
                    return;
                }
            }

            TenantContext.set(new TenantInfo(user.tenantId(), storeId,
                    Long.parseLong(user.userId()), user.audience(), user.actorId()));
        }
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
