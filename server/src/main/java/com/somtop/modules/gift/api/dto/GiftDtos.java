package com.somtop.modules.gift.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public final class GiftDtos {
    private GiftDtos() {}
    public record GiftContentRequest(String rewardType, Long rewardItemId, Integer quantity, Integer expireDays) {}
    public record GiftRequest(@NotBlank String name, String category, String description, String iconUrl, String unit,
                              Integer status, List<GiftContentRequest> contents, ChoiceRule choice) {}
    public record ChoiceRule(Integer count, List<String> options) {}
    public record ChoiceRedemption(List<String> selected) {}
    public record GiftStatusRequest(Boolean enabled, Integer status) {}
    public record RewardProductRequest(@NotBlank String name, String unit, Integer stock,
                                       Integer allowRedeem, Integer status) {}
    public record IssueRequest(@NotBlank String playerSid, Long giftId,
                               Integer expireDays, String remark, Integer quantity) {}
    public record RedeemRequest(@NotBlank String code) {}
    public record VoucherVO(Long id, String code, Long giftId, String giftName, Integer status,
                            LocalDateTime expireAt, String sourceBizId, String createdAt) {}
}
