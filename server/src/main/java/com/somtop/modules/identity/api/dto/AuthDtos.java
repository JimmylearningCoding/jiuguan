package com.somtop.modules.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;
import java.util.Map;

public final class AuthDtos {
    private AuthDtos() {}

    public record StaffLoginRequest(String tenantCode, @NotBlank String username, @NotBlank String password, Long storeId, String terminal) {}
    public record PlatformLoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record RefreshRequest(String refreshToken) {}
    public record SwitchStoreRequest(@NotNull Long storeId) {}
    public record StoreVO(Long id, String name, String address, Integer status) {}
    public record LoginResponse(String accessToken, long expiresIn, Map<String, Object> user,
                                Map<String, Object> tenant, List<StoreVO> stores,
                                List<String> permissions, boolean agreementSigned) {}
    public record MeResponse(Map<String, Object> user, Map<String, Object> tenant, List<StoreVO> stores,
                             List<String> permissions, boolean agreementSigned, AgreementVO agreement) {}
    public record AgreementVO(Long id, int version, String title, String content) {}
    public record CreateStoreRequest(@NotBlank String name, String address, String logoUrl, String bannerUrl) {}
    public record UpdateStoreRequest(String name, String address, String logoUrl, String bannerUrl) {}
    public record CreateUserRequest(@NotBlank String username, @NotBlank String password,
                                    String nickname, String phone, @NotNull Long roleId) {}
    public record UpdateUserRequest(String nickname, String phone, Long roleId) {}
    public record UserVO(Long id, String username, String nickname, String phone, Integer status,
                         Long roleId, String roleKey, String displayName, String createdAt,
                         String loginIp, String loginDate, String roleName, Long membershipId) {}
    public record RoleVO(Long id, String roleKey, String roleName, String terminal, List<String> permissions,
                         Integer status, Integer isBuiltin) {}
    public record RoleRequest(@NotBlank String roleName, String terminal, Integer status, List<String> permissions) {}
    public record AuditLogVO(Long id, String action, String targetType, Long targetId, Integer level,
                             String result, String ip, String createdAt) {}
    public record ImpersonateRequest(@NotBlank String reason) {}
    public record ImpersonateResponse(String accessToken, long expiresIn, StoreVO store) {}
    public record CustomerCaptchaRequest(@NotNull Long storeId,
                                     @NotBlank @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone) {}
    public record CustomerSmsRequest(@NotNull Long storeId,
                                     @NotBlank @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone,
                                     @NotBlank @Pattern(regexp = "[0-9a-f-]{36}") String captchaId,
                                     @NotBlank @Pattern(regexp = "[0-9]{4}", message = "请输入 4 位图形验证码") String captchaCode) {}
    public record CustomerPasswordRegisterRequest(@NotNull Long storeId,
                                     @NotBlank @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone,
                                     @NotBlank @Pattern(regexp = "[0-9a-f-]{36}") String captchaId,
                                     @NotBlank @Pattern(regexp = "[0-9]{4}", message = "请输入 4 位图形验证码") String captchaCode,
                                     @NotBlank String password, @NotNull Boolean agreedToTerms) {}
    public record PhoneConfirmationRequest(@NotBlank String password,
                                            @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
    public record CustomerLoginRequest(@NotNull Long storeId,
                                       @NotBlank @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone,
                                       @NotBlank @Pattern(regexp = "^\\d{6}$", message = "验证码须为 6 位数字") String code) {}
    public record CustomerVO(Long id, String phone, String nickname, String avatarUrl, boolean passwordSet) {}
    public record CustomerPasswordLoginRequest(@NotNull Long storeId,
                                               @NotBlank @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone,
                                               @NotBlank String password) {}
    public record CustomerRegisterRequest(@NotBlank String registrationToken, @NotBlank String nickname,
                                          String avatarUrl, @NotNull Boolean agreedToTerms, @NotBlank String password) {}
    public record CustomerSetPasswordRequest(@NotBlank String password) {}
}
