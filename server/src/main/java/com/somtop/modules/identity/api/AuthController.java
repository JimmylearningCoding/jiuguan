package com.somtop.modules.identity.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.context.TenantContext;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.TokenBlacklistService;
import com.somtop.common.web.AuthCookies;
import com.somtop.modules.identity.api.dto.AuthDtos.*;
import com.somtop.modules.identity.application.AgreementService;
import com.somtop.modules.identity.application.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final AgreementService agreementService;
    private final AuthCookies cookies;
    private final TokenBlacklistService blacklist;

    public AuthController(AuthService authService, AgreementService agreementService, AuthCookies cookies,
                          TokenBlacklistService blacklist) {
        this.authService = authService;
        this.agreementService = agreementService;
        this.cookies = cookies;
        this.blacklist = blacklist;
    }

    @PostMapping("/login")
    public ApiResult<LoginResponse> login(@Valid @RequestBody StaffLoginRequest request,
                                          HttpServletRequest http, HttpServletResponse response) {
        AuthService.SessionResult result = authService.login(request, http);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.refresh(result.refreshToken(), Duration.ofDays(7)).toString());
        return ApiResult.ok(result.response());
    }

    @PostMapping("/refresh")
    public ApiResult<LoginResponse> refresh(@CookieValue(value = "somtop_refresh", required = false) String cookieToken,
                                            @RequestBody(required = false) RefreshRequest body,
                                            HttpServletResponse response) {
        String token = cookieToken != null ? cookieToken : (body == null ? null : body.refreshToken());
        AuthService.SessionResult result = authService.refresh(token);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.refresh(result.refreshToken(), Duration.ofDays(7)).toString());
        return ApiResult.ok(result.response());
    }

    @PostMapping("/logout")
    public ApiResult<Void> logout(@CookieValue(value = "somtop_refresh", required = false) String token,
                                  @RequestHeader(value = "Authorization", required = false) String authorization,
                                  @RequestBody(required = false) RefreshRequest body,
                                  HttpServletResponse response) {
        authService.logout(token != null ? token : (body == null ? null : body.refreshToken()));
        if (authorization != null && authorization.startsWith("Bearer ")) blacklist.revoke(authorization.substring(7));
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ApiResult.ok(null);
    }

    @PostMapping("/switch-store")
    public ApiResult<LoginResponse> switchStore(@Valid @RequestBody SwitchStoreRequest request,
                                                @AuthenticationPrincipal JwtUser principal,
                                                @CookieValue(value = "somtop_refresh", required = false) String refreshToken,
                                                @RequestHeader(value = "Authorization", required = false) String authorization,
                                                HttpServletResponse response) {
        AuthService.SessionResult result = authService.switchStore(principal, request.storeId());
        authService.logout(refreshToken);
        if (authorization != null && authorization.startsWith("Bearer ")) blacklist.revoke(authorization.substring(7));
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.refresh(result.refreshToken(), Duration.ofDays(7)).toString());
        return ApiResult.ok(result.response());
    }

    @GetMapping("/me")
    public ApiResult<MeResponse> me(@AuthenticationPrincipal JwtUser principal) {
        return ApiResult.ok(authService.me(principal));
    }

    @GetMapping("/agreement")
    public ApiResult<AgreementVO> agreement() {
        return ApiResult.ok(agreementService.vo(TenantContext.tenantId()));
    }

    @PostMapping("/agreement/accept")
    public ApiResult<Void> acceptAgreement(HttpServletRequest request) {
        agreementService.accept(TenantContext.tenantId(), TenantContext.userId(), request);
        return ApiResult.ok(null);
    }
}
