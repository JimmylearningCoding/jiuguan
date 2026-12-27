package com.somtop.modules.platform.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public final class PlatformDtos {
    private PlatformDtos() {}

    public record TenantRequest(@NotBlank String code, @NotBlank String name, String contactName,
                                String contactPhone, Long planId, LocalDate expireAt, Integer status) {}
    public record TenantStatusRequest(@NotNull Integer status) {}
    public record TenantBrandingRequest(@NotBlank @Size(max = 80) String brandName) {}
    public record StoreRequest(@NotNull Long tenantId, @NotBlank String name, String address, Integer status) {}
    public record StoreStatusRequest(@NotNull Integer status) {}

    public record PlanRequest(@NotBlank String name, Integer storeLimit, Integer staffLimit,
                              Long priceCent, JsonNode features, Integer status) {}
    public record SubscriptionRequest(@NotNull Long tenantId, @NotNull Long planId,
                                      LocalDate startAt, LocalDate endAt) {}
    public record BillingRequest(@NotNull Long tenantId, @NotBlank String period,
                                 @NotNull Long amountCent) {}
    public record BillingPayRequest(@NotBlank String method) {}
    public record FeatureRequest(@NotNull Long tenantId, @NotNull Long storeId,
                                 @NotBlank String featureKey, @NotNull Boolean enabled) {}
    public record TemplateRequest(@NotBlank String type, @NotBlank String name,
                                  @NotNull JsonNode payload, Integer status) {}

    public record OnboardingRequest(@NotBlank String tenantCode, @NotBlank String tenantName,
                                    String contactName, String contactPhone,
                                    @NotNull Long planId, LocalDate expireAt,
                                    @NotBlank String storeName, String storeAddress,
                                    @NotBlank String ownerUsername, @NotBlank String ownerPassword,
                                    String ownerName, String ownerPhone,
                                    List<String> featureKeys, List<Long> templateIds, String remark) {}
    public record OnboardingResult(Long tenantId, Long storeId, Long ownerUserId,
                                   String tenantCode, String storeName, String ownerUsername) {}
}
