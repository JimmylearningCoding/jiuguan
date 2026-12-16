package com.somtop.modules.player.api.dto;

import com.somtop.modules.asset.domain.BonusBatchEntity;
import com.somtop.modules.asset.domain.DebtEntity;
import com.somtop.modules.asset.domain.ItemBatchView;
import com.somtop.modules.asset.domain.WalletEntity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public final class PlayerDtos {
    private PlayerDtos() {}

    public record CreatePlayerRequest(@NotBlank String name, String phone, String avatarUrl) {}
    public record ResetCustomerPasswordRequest(@NotBlank String password) {}
    public record UpdatePlayerRequest(String name, String phone, String avatarUrl, Integer status, Integer specialScoreDelta) {}
    public record PlayerVO(Long id, String sid, Long customerId, String name, String phone, String avatarUrl,
                           Integer status, Integer specialScore, Long principalCent, Long bonusCent,
                           Long frozenCent, String createdAt) {}
    public record AssetSummary(PlayerVO player, WalletEntity wallet, List<BonusBatchEntity> bonusBatches,
                               List<ItemBatchView> itemBatches, List<DebtEntity> debts, Long todayGameCardUsedCount) {}
    public record WalletAdjustRequest(@NotBlank String direction, @NotNull Long amountCent,
                                      Long principalCent, Long bonusCent, Integer bonusDays,
                                      @NotBlank String reason) {}
    public record ItemAdjustRequest(@NotNull Long itemId, @NotBlank String direction,
                                    @NotNull Long quantity, Integer expireDays, String batchNo,
                                    @NotBlank String reason) {}
    public record ItemBatchExpiryRequest(String expireDate) {}
    public record DebtCreateRequest(@NotBlank String bizType, @NotNull Long amountCent, String remark) {}
    public record DebtClearRequest(@NotNull Long amountCent, String remark) {}
    public record DebtVoidRequest(@NotBlank String reason) {}
    public record RechargeRequest(@NotBlank String playerSid, @NotNull Long tierId,
                                  String method, String remark) {}
    public record RechargeTierRequest(@NotNull Long amountCent, Long bonusCent, Integer bonusDays,
                                      Integer enabled, Integer sort) {}
    public record PageResponse(List<PlayerVO> rows, long total, int page, int pageSize) {}
}
