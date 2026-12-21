package com.somtop.modules.battle.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class BattleDtos {
    private BattleDtos() {}

    public record TemplateRequest(@NotBlank String name, String code, Integer modelId, @NotBlank String battleType,
                                  String tableMode, Integer status, JsonNode config) {}
    public record TemplateVO(Long id, Integer modelId, String name, String code, String battleType, String tableMode,
                             Integer status, Integer version, JsonNode config) {}
    public record TemplateStatusRequest(Boolean enabled, Integer status) {}
    public record RoomRequest(Integer tableId, @NotBlank String name, Integer seatCount, Integer status) {}
    public record RoomVO(Long id, Integer tableId, String name, Integer seatCount, Integer status, String createAdminName, java.time.LocalDateTime createTime) {}
    public record BoothRequest(Integer boothNo, String name, Integer sort, Integer status) {}
    public record BoothVO(Long id, Integer boothNo, String name, Integer sort, Integer status, String createAdminName, java.time.LocalDateTime createTime) {}

    public record CreateBattleRequest(@NotNull Long templateId, @NotEmpty List<Long> roomIds,
                                      @NotBlank String name, @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime openTime,
                                      @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
                                      String remark, Integer rebuyLimit) {}
    public record BattleVO(Long id, String name, Integer status, String templateName, String roomName,
                           LocalDateTime openTime, LocalDateTime startTime, Integer playerCount, Integer tableCount,
                           String battleType, String templateCode, Integer templateVersion, String tableNames,
                           LocalDateTime expectedStartAt, LocalDateTime createdAt, LocalDateTime settledAt,
                           LocalDateTime endTime, String createdByName, Integer pendingCount,
                           Integer confirmedCount, String remark) {}
    public record BattleTableVO(Long id, Long roomId, String tableName, Integer seatCount, LocalDateTime closedAt) {}
    public record PlayerVO(Long id, Long playerId, String sid, String name, String phone, String avatarUrl,
                           Long tableId, Integer seatNo, Integer status, Integer rebuyCount,
                           Integer rankNo, Integer score, String ticketStatus,
                           Long chips, Integer addOnCount, Long gameCardBalance, Long pendingSeconds) {}
    public record BattleDetailVO(BattleVO battle, List<BattleTableVO> tables, List<PlayerVO> players,
                                 JsonNode config, List<Long> roomIds, Long controllerUserId, RebuyOffer rebuyOffer) {}
    public record RebuyOffer(int level, long chips) {}
    public record JoinRequest(@NotBlank String sid, Long tableId, Integer seatNo) {}
    public record SeatRequest(@NotNull Long tableId, @NotNull Integer seatNo) {}
    public record MttMoveTarget(@NotNull Long playerId, @NotNull Long tableId) {}
    public record MttMovePlanRequest(@NotNull Long sourceTableId, @NotEmpty List<@Valid MttMoveTarget> targets) {}
    public record LiveEventRequest(@NotNull Long tableId) {}
    public record RebuyRequest(@NotNull Long tableId, Long expectedChips) {}
    public record DropRequest(Long tableId, String reason) {}
    public record WithdrawRequest(Long tableId, String reason) {}
    public record RankInput(@NotBlank String sid, @NotNull Integer rank, Integer score) {}
    public record SettlementRequest(@NotEmpty List<RankInput> players) {}
    public record SettlementRankVO(String sid, String name, Integer rank, Integer score) {}
    public record SingleTableSettlementPreview(Long battleId, List<SettlementRankVO> players) {}
    public record TransferAssignmentRequest(@NotNull Long dealerId, String reason) {}
    public record RevokeAssignmentRequest(String reason) {}
    public record TableAssignmentVO(Long id, Long battleId, Long tableId, String tableName, Long dealerId,
                                    String dealerName, Long assignedBy, String assignedByName, String source,
                                    LocalDateTime startedAt, LocalDateTime endedAt, Long endedBy, String endedByName,
                                    String endReason, boolean active) {}
    public record TableAssignmentBoardVO(List<TableAssignmentVO> assignments,
                                         List<Map<String, Object>> operations,
                                         List<Map<String, Object>> audits) {}
    public record VoidRequest(@NotBlank String reason, Boolean confirm) {}
    public record WorkLogVO(Long id, Long battleId, Long dealerId, String dealerName, Integer minutes, Integer status, java.time.LocalDateTime createdAt) {}
    public record WorkLogUpdateRequest(Integer minutes, Integer status) {}
}
