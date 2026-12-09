package com.somtop.common.web;

import jakarta.servlet.http.HttpServletRequest;

public final class RequestUtils {
    private RequestUtils() {}
    public static String ip(HttpServletRequest request) {
        if (request == null) return "";
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) return xff.split(",")[0].trim();
        return request.getRemoteAddr();
    }
    public static String ua(HttpServletRequest request) {
        if (request == null) return "";
        String ua = request.getHeader("User-Agent");
        return ua == null ? "" : (ua.length() > 255 ? ua.substring(0, 255) : ua);
    }
}
