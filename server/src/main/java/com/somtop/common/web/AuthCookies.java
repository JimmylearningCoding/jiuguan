package com.somtop.common.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class AuthCookies {
    private final boolean secure;
    public AuthCookies(@Value("${somtop.security.cookie-secure:false}") boolean secure) { this.secure = secure; }
    public ResponseCookie refresh(String token, Duration maxAge) { return CookieUtils.refresh(token, maxAge, secure); }
    public ResponseCookie clear() { return CookieUtils.clear(secure); }
}
