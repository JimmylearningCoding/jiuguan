package com.somtop.modules.platform.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.TokenBlacklistService;
import com.somtop.common.web.AuthCookies;
import com.somtop.modules.identity.api.dto.AuthDtos.PlatformLoginRequest;
import com.somtop.modules.identity.api.dto.AuthDtos.RefreshRequest;
import com.somtop.modules.platform.application.PlatformAuthService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/platform/v1/auth")
public class PlatformAuthController {
    private final PlatformAuthService authService;
    private final AuthCookies cookies;
    private final TokenBlacklistService blacklist;

    public PlatformAuthController(PlatformAuthService authService, AuthCookies cookies, TokenBlacklistService blacklist) {
        this.authService = authService;
        this.cookies = cookies;
        this.blacklist = blacklist;
    }

    @PostMapping("/login")
    public ApiResult<Map<String, Object>> login(@Valid @RequestBody PlatformLoginRequest request, HttpServletResponse response) {
        PlatformAuthService.SessionResult result = authService.login(request);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.refresh(result.refreshToken(), Duration.ofHours(8)).toString());
        return ApiResult.ok(Map.of("accessToken", result.accessToken(), "expiresIn", result.expiresIn(),
                "user", result.user()));
    }

    @PostMapping("/refresh")
    public ApiResult<Map<String, Object>> refresh(@CookieValue(value = "somtop_refresh", required = false) String cookieToken,
                                                  @RequestBody(required = false) RefreshRequest body,
                                                  HttpServletResponse response) {
        String token = cookieToken != null ? cookieToken : (body == null ? null : body.refreshToken());
        PlatformAuthService.SessionResult result = authService.refresh(token);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.refresh(result.refreshToken(), Duration.ofHours(8)).toString());
        return ApiResult.ok(Map.of("accessToken", result.accessToken(), "expiresIn", result.expiresIn(),
                "user", result.user()));
    }

    @PostMapping("/logout")
    public ApiResult<Void> logout(@CookieValue(value = "somtop_refresh", required = false) String token,
                                  @RequestHeader(value = "Authorization", required = false) String authorization,
                                  HttpServletResponse response) {
        authService.logout(token);
        if (authorization != null && authorization.startsWith("Bearer ")) blacklist.revoke(authorization.substring(7));
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ApiResult.ok(null);
    }

    @GetMapping("/me")
    public ApiResult<Map<String, Object>> me(@AuthenticationPrincipal JwtUser principal) {
        return ApiResult.ok(authService.me(principal));
    }
}
