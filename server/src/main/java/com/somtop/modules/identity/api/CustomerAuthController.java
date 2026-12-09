package com.somtop.modules.identity.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.common.security.TokenBlacklistService;
import com.somtop.common.web.AuthCookies;
import com.somtop.modules.identity.api.dto.AuthDtos.*;
import com.somtop.modules.identity.application.CustomerAuthService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customer")
public class CustomerAuthController {
    private final CustomerAuthService customerAuthService;
    private final AuthCookies cookies;
    private final RefreshTokenService refreshTokenService;
    private final TokenBlacklistService blacklist;

    public CustomerAuthController(CustomerAuthService customerAuthService, AuthCookies cookies,
                                  RefreshTokenService refreshTokenService, TokenBlacklistService blacklist) {
        this.customerAuthService = customerAuthService;
        this.cookies = cookies;
        this.refreshTokenService = refreshTokenService;
        this.blacklist = blacklist;
    }

    @PostMapping("/auth/sms")
    public ApiResult<Map<String, Object>> sms(@Valid @RequestBody CustomerSmsRequest request) {
        String code = customerAuthService.sendCode(request.storeId(), request.phone());
        return ApiResult.ok(code == null ? Map.of("sent", true) : Map.of("sent", true, "debugCode", code));
    }

    @PostMapping("/auth/login")
    public ApiResult<Map<String, Object>> login(@Valid @RequestBody CustomerLoginRequest request,
                                                HttpServletResponse response) {
        CustomerAuthService.SessionResult result = customerAuthService.login(request.storeId(), request.phone(), request.code());
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.refresh(result.refreshToken(), Duration.ofDays(30)).toString());
        return ApiResult.ok(Map.of("accessToken", result.accessToken(), "expiresIn", result.expiresIn(),
                "customer", result.customer()));
    }

    @GetMapping("/me")
    public ApiResult<Map<String, Object>> me(@AuthenticationPrincipal JwtUser principal) {
        return ApiResult.ok(customerAuthService.me(principal));
    }

    @PostMapping("/auth/logout")
    public ApiResult<Void> logout(@CookieValue(value = "somtop_refresh", required = false) String token,
                                  @RequestHeader(value = "Authorization", required = false) String authorization,
                                  HttpServletResponse response) {
        refreshTokenService.revoke(token);
        if (authorization != null && authorization.startsWith("Bearer ")) blacklist.revoke(authorization.substring(7));
        response.addHeader(org.springframework.http.HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ApiResult.ok(null);
    }
}
