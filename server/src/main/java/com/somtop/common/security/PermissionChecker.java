package com.somtop.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 支持 *:*:* 与段级通配：*:view、battle:*、battle:settle。
 * Controller 使用 @PreAuthorize("@perm.has('battle:settle')")。
 */
@Component("perm")
public class PermissionChecker {
    public boolean has(String required) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return false;
        for (GrantedAuthority authority : auth.getAuthorities()) {
            if (matches(authority.getAuthority(), required)) return true;
        }
        return false;
    }

    static boolean matches(String granted, String required) {
        if (granted == null || required == null) return false;
        if ("*:*:*".equals(granted) || granted.equals(required)) return true;
        String[] g = granted.split(":");
        String[] r = required.split(":");
        if (g.length != r.length) return false;
        for (int i = 0; i < g.length; i++) {
            if (!"*".equals(g[i]) && !g[i].equals(r[i])) return false;
        }
        return true;
    }
}
