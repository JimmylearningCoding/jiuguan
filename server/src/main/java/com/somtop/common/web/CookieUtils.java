package com.somtop.common.web;

import org.springframework.http.ResponseCookie;

import java.time.Duration;

public final class CookieUtils {
    public static final String REFRESH_COOKIE = "somtop_refresh";
    private CookieUtils() {}

    public static ResponseCookie refresh(String value, Duration maxAge, boolean secure) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/api")
                .maxAge(maxAge)
                .build();
    }

    public static ResponseCookie clear(boolean secure) {
        return refresh("", Duration.ZERO, secure);
    }
}
