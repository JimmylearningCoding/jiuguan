package com.somtop.modules.identity.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.common.security.TokenBlacklistService;
import com.somtop.common.web.AuthCookies;
import com.somtop.modules.identity.api.dto.AuthDtos.*;
import com.somtop.modules.identity.application.CustomerAuthService;
import com.somtop.modules.identity.application.SmsCaptcha;
import com.somtop.modules.file.application.FileStorageService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/customer")
public class CustomerAuthController {
    private final CustomerAuthService customerAuthService;
    private final SmsCaptcha captcha;
    private final AuthCookies cookies;
    private final RefreshTokenService refreshTokenService;
    private final TokenBlacklistService blacklist;
    private final FileStorageService files;

    public CustomerAuthController(CustomerAuthService customerAuthService, AuthCookies cookies,
                                  RefreshTokenService refreshTokenService, TokenBlacklistService blacklist,
                                  FileStorageService files, SmsCaptcha captcha) {
        this.captcha = captcha;
        this.customerAuthService = customerAuthService;
        this.cookies = cookies;
        this.refreshTokenService = refreshTokenService;
        this.blacklist = blacklist;
        this.files = files;
    }

    @PostMapping("/auth/sms/captcha")
    public ApiResult<SmsCaptcha.Challenge> captcha(@Valid @RequestBody CustomerCaptchaRequest request,
                                                    HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return ApiResult.ok(captcha.issue(request.storeId(), request.phone()));
    }

    @PostMapping("/auth/sms")
    public ApiResult<Map<String, Object>> sms(@Valid @RequestBody CustomerSmsRequest request) {
        captcha.consume(request.storeId(), request.phone(), request.captchaId(), request.captchaCode());
        String code = customerAuthService.sendCode(request.storeId(), request.phone());
        return ApiResult.ok(code == null ? Map.of("sent", true) : Map.of("sent", true, "debugCode", code));
    }

    @PostMapping("/auth/login")
    public ApiResult<Map<String, Object>> login(@Valid @RequestBody CustomerLoginRequest request,
                                                HttpServletResponse response) {
        CustomerAuthService.LoginResult result = customerAuthService.login(request.storeId(), request.phone(), request.code());
        if (result.registrationToken() != null) {
            return ApiResult.ok(Map.of("registrationRequired", true,
                    "registrationToken", result.registrationToken(), "customer", result.customer()));
        }
        CustomerAuthService.SessionResult session = result.session();
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.customerRefresh(session.refreshToken(), Duration.ofDays(30)).toString());
        return ApiResult.ok(Map.of("accessToken", session.accessToken(), "expiresIn", session.expiresIn(),
                "customer", session.customer()));
    }

    @PostMapping("/auth/password-register")
    public ApiResult<Map<String, Object>> passwordRegister(@Valid @RequestBody CustomerPasswordRegisterRequest request,
                                                          HttpServletResponse response) {
        captcha.consume(request.storeId(), request.phone(), request.captchaId(), request.captchaCode());
        return sessionResponse(customerAuthService.passwordRegister(request.storeId(), request.phone(),
                request.password(), request.agreedToTerms()), response);
    }

    @PostMapping("/auth/password-login")
    public ApiResult<Map<String, Object>> passwordLogin(@Valid @RequestBody CustomerPasswordLoginRequest request,
                                                       HttpServletResponse response) {
        CustomerAuthService.LoginResult result = customerAuthService.passwordLogin(request.storeId(), request.phone(), request.password());
        return sessionResponse(result.session(), response);
    }

    private ApiResult<Map<String, Object>> sessionResponse(CustomerAuthService.SessionResult session, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.customerRefresh(session.refreshToken(), Duration.ofDays(30)).toString());
        return ApiResult.ok(Map.of("accessToken", session.accessToken(), "expiresIn", session.expiresIn(),
                "customer", session.customer()));
    }

    @PostMapping("/me/phone/sms")
    @org.springframework.security.access.prepost.PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> sendConfirmation(@AuthenticationPrincipal JwtUser user,
                                                           @Valid @RequestBody CustomerSmsRequest request) {
        captcha.consume(request.storeId(), request.phone(), request.captchaId(), request.captchaCode());
        String code = customerAuthService.sendConfirmation(user, request.storeId(), request.phone());
        return ApiResult.ok(code == null ? Map.of("sent", true) : Map.of("sent", true, "debugCode", code));
    }

    @PostMapping("/me/phone/confirm")
    @org.springframework.security.access.prepost.PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Boolean>> confirmPhone(@AuthenticationPrincipal JwtUser user,
                                                        @Valid @RequestBody PhoneConfirmationRequest request) {
        customerAuthService.confirmPhone(user, request.password(), request.code());
        return ApiResult.ok(Map.of("verified", true));
    }

    @PostMapping("/auth/password")
    @org.springframework.security.access.prepost.PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> setPassword(@Valid @RequestBody CustomerSetPasswordRequest request,
                                                      @AuthenticationPrincipal JwtUser principal) {
        return ApiResult.ok(customerAuthService.setPassword(principal, request.password()));
    }

    @PostMapping("/auth/register")
    public ApiResult<Map<String, Object>> register(@Valid @RequestBody CustomerRegisterRequest request,
                                                   HttpServletResponse response) {
        CustomerAuthService.SessionResult result = customerAuthService.register(request.registrationToken(),
                request.nickname(), request.avatarUrl(), Boolean.TRUE.equals(request.agreedToTerms()), request.password());
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.customerRefresh(result.refreshToken(), Duration.ofDays(30)).toString());
        return ApiResult.ok(Map.of("accessToken", result.accessToken(), "expiresIn", result.expiresIn(),
                "customer", result.customer()));
    }

    @PostMapping("/auth/avatar")
    public ApiResult<Map<String, Object>> avatar(@RequestPart("file") MultipartFile file,
                                                 @RequestHeader("X-Registration-Token") String token) {
        customerAuthService.registrationIdentity(token);
        return ApiResult.ok(files.store(file));
    }

    @PostMapping("/profile/avatar")
    @org.springframework.security.access.prepost.PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> profileAvatar(@RequestPart("file") MultipartFile file) {
        return ApiResult.ok(files.store(file));
    }

    @GetMapping("/stores")
    public ApiResult<List<StoreVO>> stores(@AuthenticationPrincipal JwtUser principal,
                                           @RequestParam(required = false) Long storeId) {
        return ApiResult.ok(customerAuthService.stores(principal, storeId));
    }

    @PostMapping("/auth/refresh")
    public ApiResult<Map<String, Object>> refresh(
            @CookieValue(value = "somtop_customer_refresh", required = false) String token,
            HttpServletResponse response) {
        CustomerAuthService.SessionResult result = customerAuthService.refresh(token);
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.customerRefresh(result.refreshToken(), Duration.ofDays(30)).toString());
        return ApiResult.ok(Map.of("accessToken", result.accessToken(), "expiresIn", result.expiresIn(),
                "customer", result.customer()));
    }

    @PostMapping("/auth/switch-store")
    @org.springframework.security.access.prepost.PreAuthorize("@perm.has('customer:self')")
    public ApiResult<Map<String, Object>> switchStore(@Valid @RequestBody SwitchStoreRequest request,
                                                      @AuthenticationPrincipal JwtUser principal,
                                                      @CookieValue(value = "somtop_customer_refresh", required = false) String refreshToken,
                                                      @RequestHeader(value = "Authorization", required = false) String authorization,
                                                      HttpServletResponse response) {
        CustomerAuthService.SessionResult result = customerAuthService.switchStore(principal, request.storeId());
        refreshTokenService.revoke(refreshToken);
        if (authorization != null && authorization.startsWith("Bearer ")) blacklist.revoke(authorization.substring(7));
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.customerRefresh(result.refreshToken(), Duration.ofDays(30)).toString());
        return ApiResult.ok(Map.of("accessToken", result.accessToken(), "expiresIn", result.expiresIn(),
                "customer", result.customer()));
    }

    @GetMapping("/me")
    public ApiResult<Map<String, Object>> me(@AuthenticationPrincipal JwtUser principal) {
        return ApiResult.ok(customerAuthService.me(principal));
    }

    @PostMapping("/auth/logout")
    public ApiResult<Void> logout(@CookieValue(value = "somtop_customer_refresh", required = false) String token,
                                  @RequestHeader(value = "Authorization", required = false) String authorization,
                                  HttpServletResponse response) {
        refreshTokenService.revoke(token);
        if (authorization != null && authorization.startsWith("Bearer ")) blacklist.revoke(authorization.substring(7));
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clearCustomer().toString());
        return ApiResult.ok(null);
    }
}
