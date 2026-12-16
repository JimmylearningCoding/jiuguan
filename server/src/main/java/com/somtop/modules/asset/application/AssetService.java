package com.somtop.modules.asset.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.asset.domain.*;
import com.somtop.modules.asset.infrastructure.*;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.domain.RechargeTierEntity;
import com.somtop.modules.item.infrastructure.ItemMapper;
import com.somtop.modules.item.infrastructure.RechargeTierMapper;
import com.somtop.modules.player.api.dto.PlayerDtos.*;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.domain.PlayerView;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AssetService {
    private final PlayerMapper playerMapper;
    private final WalletMapper walletMapper;
    private final WalletLogMapper walletLogMapper;
    private final BonusBatchMapper bonusBatchMapper;
    private final ItemBatchMapper itemBatchMapper;
    private final ItemLogMapper itemLogMapper;
    private final DebtMapper debtMapper;
    private final DebtLogMapper debtLogMapper;
    private final ItemMapper itemMapper;
    private final RechargeTierMapper tierMapper;
    private final AuditService auditService;

    public AssetService(PlayerMapper playerMapper, WalletMapper walletMapper, WalletLogMapper walletLogMapper,
                        BonusBatchMapper bonusBatchMapper, ItemBatchMapper itemBatchMapper, ItemLogMapper itemLogMapper,
                        DebtMapper debtMapper, DebtLogMapper debtLogMapper, ItemMapper itemMapper,
                        RechargeTierMapper tierMapper, AuditService auditService) {
        this.playerMapper = playerMapper;
        this.walletMapper = walletMapper;
        this.walletLogMapper = walletLogMapper;
        this.bonusBatchMapper = bonusBatchMapper;
        this.itemBatchMapper = itemBatchMapper;
        this.itemLogMapper = itemLogMapper;
        this.debtMapper = debtMapper;
        this.debtLogMapper = debtLogMapper;
        this.itemMapper = itemMapper;
        this.tierMapper = tierMapper;
        this.auditService = auditService;
    }

    public AssetSummary summary(String sid) {
        PlayerView player = playerMapper.findBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        LocalDateTime startAt = LocalDate.now(zone).atStartOfDay();
        LocalDateTime endAt = startAt.plusDays(1);
        Long todayGameCardUsed = itemLogMapper.todayGameCardUsed(player.tenantId, player.storeId, player.id, startAt, endAt);
        return new AssetSummary(toVO(player), wallet(player.id), bonusBatchMapper.listUsable(player.tenantId, player.storeId, player.id),
                itemBatchMapper.listUsable(player.tenantId, player.storeId, player.id), debtMapper.listByPlayer(player.tenantId, player.storeId, player.id),
                todayGameCardUsed == null ? 0L : todayGameCardUsed);
    }

    @Transactional
    public AssetSummary updateItemBatchExpiry(String sid, Long batchId, String expireDate) {
        PlayerView player = requirePlayer(sid);
        ItemBatchView batch = itemBatchMapper.findEditable(player.tenantId, player.storeId, player.id, batchId);
        if (batch == null) throw new BusinessException(ErrorCode.NOT_FOUND, "卡批次不存在或已失效");
        if (!Set.of("GAME_CARD", "DRINK_CARD").contains(String.valueOf(batch.itemType))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "仅支持调整游戏卡或酒卡批次有效期");
        }
        LocalDateTime expireAt = null;
        if (expireDate != null && !expireDate.isBlank()) {
            try {
                expireAt = LocalDate.parse(expireDate.trim()).atTime(23, 59, 59);
            } catch (Exception e) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "有效期日期格式不正确");
            }
        }
        int updated = itemBatchMapper.updateExpiry(player.tenantId, player.storeId, player.id, batchId, expireAt);
        if (updated == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "卡批次不存在或已失效");
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("batchId", batchId);
        detail.put("itemId", batch.itemId);
        detail.put("itemType", batch.itemType);
        detail.put("expireAt", expireAt == null ? null : expireAt.toString());
        auditService.record("ASSET_ITEM_EXPIRY", "PLAYER", player.id, 2, detail);
        return summary(sid);
    }

    @Transactional
    public AssetSummary adjustWallet(String sid, WalletAdjustRequest req, String idemKey) {
        requireIdem(idemKey);
        PlayerView player = requirePlayer(sid);
        WalletLogEntity exists = walletLogMapper.findByIdem(idemKey);
        if (exists != null) {
            if (!exists.playerId.equals(player.id)) throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已被其他玩家使用");
            return summary(sid);
        }
        WalletEntity wallet = lockWallet(player);
        long amount = req.amountCent();
        if (amount <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "金额必须大于 0");
        String direction = req.direction().toUpperCase();
        long principal;
        long bonus;
        if ("CREDIT".equals(direction)) {
            principal = req.principalCent() == null ? amount : req.principalCent();
            bonus = req.bonusCent() == null ? 0 : req.bonusCent();
            if (principal < 0 || bonus < 0 || principal + bonus != amount) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "本金 + 赠金必须等于调整金额");
            }
            wallet.principalCent += principal;
            wallet.bonusCent += bonus;
            if (bonus > 0) createBonusBatch(player, bonus, "ADJUST", req.bonusDays());
        } else if ("DEBIT".equals(direction)) {
            if (wallet.principalCent + wallet.bonusCent < amount) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "余额不足");
            }
            principal = Math.min(wallet.principalCent, amount);
            bonus = amount - principal;
            if (bonus > 0) consumeBonus(player, bonus);
            wallet.principalCent -= principal;
            wallet.bonusCent -= bonus;
        } else {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "direction 必须是 CREDIT/DEBIT");
        }
        wallet.version = wallet.version == null ? 1 : wallet.version + 1;
        walletMapper.updateById(wallet);
        WalletLogEntity log = new WalletLogEntity();
        log.tenantId = player.tenantId;
        log.storeId = player.storeId;
        log.playerId = player.id;
        log.bizType = "ADJUST";
        log.bizId = "ADJ-" + idemKey;
        log.direction = "CREDIT".equals(direction) ? 1 : 2;
        log.amountCent = amount;
        log.principalAfter = wallet.principalCent;
        log.bonusAfter = wallet.bonusCent;
        log.operatorId = TenantContext.userId();
        log.remark = req.reason();
        log.idempotencyKey = idemKey;
        try { walletLogMapper.insert(log); }
        catch (DuplicateKeyException e) { return summary(sid); }
        auditService.record("ASSET_WALLET_ADJUST", "PLAYER", player.id, 2,
                Map.of("direction", direction, "amountCent", amount, "principalCent", principal, "bonusCent", bonus, "reason", req.reason()));
        return summary(sid);
    }

    @Transactional
    public AssetSummary adjustItem(String sid, ItemAdjustRequest req, String idemKey) {
        requireIdem(idemKey);
        PlayerView player = requirePlayer(sid);
        ItemLogEntity exists = itemLogMapper.findByIdem(idemKey);
        if (exists != null) {
            if (!exists.playerId.equals(player.id)) throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已被其他玩家使用");
            return summary(sid);
        }
        ItemEntity item = itemMapper.findOne(req.itemId(), player.tenantId, player.storeId);
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "商品/道具不存在");
        if (req.quantity() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "数量必须大于 0");
        String direction = req.direction().toUpperCase();
        Long batchId = null;
        long change;
        if ("CREDIT".equals(direction)) {
            if (req.expireDays() != null && req.expireDays() < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "有效期天数不能小于 0");
            ItemBatchEntity batch = new ItemBatchEntity();
            batch.tenantId = player.tenantId;
            batch.storeId = player.storeId;
            batch.playerId = player.id;
            batch.itemId = item.id;
            batch.quantity = req.quantity();
            batch.remaining = req.quantity();
            batch.batchNo = req.batchNo() == null || req.batchNo().isBlank() ? "ADJ-" + idemKey : req.batchNo();
            batch.expireAt = req.expireDays() == null || req.expireDays() == 0 ? null : LocalDateTime.now().plusDays(req.expireDays());
            itemBatchMapper.insert(batch);
            batchId = batch.id;
            change = req.quantity();
        } else if ("DEBIT".equals(direction)) {
            List<ItemBatchEntity> batches = itemBatchMapper.lockUsable(player.tenantId, player.storeId, player.id, item.id);
            long remaining = req.quantity();
            for (ItemBatchEntity batch : batches) {
                if (remaining <= 0) break;
                long take = Math.min(batch.remaining, remaining);
                int updated = itemBatchMapper.consume(batch.id, take);
                if (updated == 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "券卡批次扣减失败，请重试");
                if (batchId == null) batchId = batch.id;
                remaining -= take;
            }
            if (remaining > 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "券卡余额不足");
            change = -req.quantity();
        } else {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "direction 必须是 CREDIT/DEBIT");
        }
        ItemLogEntity log = new ItemLogEntity();
        log.tenantId = player.tenantId;
        log.storeId = player.storeId;
        log.playerId = player.id;
        log.itemId = item.id;
        log.batchId = batchId;
        log.changeQty = change;
        log.bizType = "ADJUST";
        log.bizId = "ADJ-" + idemKey;
        log.operatorId = TenantContext.userId();
        log.remark = req.reason();
        log.idempotencyKey = idemKey;
        try { itemLogMapper.insert(log); }
        catch (DuplicateKeyException e) { return summary(sid); }
        auditService.record("ASSET_ITEM_ADJUST", "PLAYER", player.id, 2,
                Map.of("itemId", item.id, "direction", direction, "quantity", req.quantity(), "reason", req.reason()));
        return summary(sid);
    }

    @Transactional
    public AssetSummary recharge(String idemKey, RechargeRequest req) {
        requireIdem(idemKey);
        PlayerView player = requirePlayer(req.playerSid());
        WalletLogEntity existing = walletLogMapper.findByIdem(idemKey);
        if (existing != null) {
            if (!existing.playerId.equals(player.id)) throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已被其他玩家使用");
            return summary(req.playerSid());
        }
        RechargeTierEntity tier = tierMapper.findOne(req.tierId(), player.tenantId, player.storeId);
        if (tier == null || tier.enabled == null || tier.enabled != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "充值档位不可用");
        }
        WalletEntity wallet = lockWallet(player);
        wallet.principalCent += tier.amountCent;
        wallet.bonusCent += tier.bonusCent == null ? 0 : tier.bonusCent;
        wallet.version = wallet.version == null ? 1 : wallet.version + 1;
        walletMapper.updateById(wallet);
        if (tier.bonusCent != null && tier.bonusCent > 0) {
            createBonusBatch(player, tier.bonusCent, "RECHARGE", tier.bonusDays);
        }
        WalletLogEntity log = new WalletLogEntity();
        log.tenantId = player.tenantId;
        log.storeId = player.storeId;
        log.playerId = player.id;
        log.bizType = "RECHARGE";
        log.bizId = "RCG-" + idemKey;
        log.direction = 1;
        log.amountCent = tier.amountCent + (tier.bonusCent == null ? 0 : tier.bonusCent);
        log.principalAfter = wallet.principalCent;
        log.bonusAfter = wallet.bonusCent;
        log.operatorId = TenantContext.userId();
        log.remark = "充值 " + (tier.amountCent / 100.0) + " 元" + (req.remark() == null ? "" : " · " + req.remark());
        log.idempotencyKey = idemKey;
        walletLogMapper.insert(log);
        auditService.record("ASSET_RECHARGE", "PLAYER", player.id, 2,
                Map.of("tierId", tier.id, "amountCent", tier.amountCent, "bonusCent", tier.bonusCent == null ? 0 : tier.bonusCent));
        return summary(req.playerSid());
    }

    @Transactional
    public void createDebt(String sid, DebtCreateRequest req) {
        PlayerView player = requirePlayer(sid);
        if (req.amountCent() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "欠费金额必须大于 0");
        DebtEntity debt = new DebtEntity();
        debt.tenantId = player.tenantId;
        debt.storeId = player.storeId;
        debt.playerId = player.id;
        debt.bizType = req.bizType();
        debt.bizId = "DEBT-" + System.currentTimeMillis();
        debt.amountCent = req.amountCent();
        debt.paidCent = 0L;
        debt.status = 0;
        debt.remark = req.remark();
        debtMapper.insert(debt);
        debtLog(player, debt, "CREATE", req.amountCent(), req.remark());
        auditService.record("ASSET_DEBT_CREATE", "PLAYER", player.id, 1, Map.of("amountCent", req.amountCent()));
    }

    @Transactional
    public void clearDebt(String sid, Long debtId, DebtClearRequest req) {
        PlayerView player = requirePlayer(sid);
        DebtEntity debt = debtMapper.lock(debtId, player.tenantId, player.storeId);
        if (debt == null || !debt.playerId.equals(player.id)) throw new BusinessException(ErrorCode.NOT_FOUND, "欠费不存在");
        if (debt.status != 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "欠费已处理");
        long remaining = debt.amountCent - debt.paidCent;
        if (req.amountCent() <= 0 || req.amountCent() > remaining) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "清欠金额必须大于 0 且不超过剩余欠费");
        }
        debt.paidCent += req.amountCent();
        if (debt.paidCent >= debt.amountCent) debt.status = 1;
        debtMapper.updateById(debt);
        debtLog(player, debt, "CLEAR", req.amountCent(), req.remark());
        auditService.record("ASSET_DEBT_CLEAR", "PLAYER", player.id, 2, Map.of("debtId", debt.id, "amountCent", req.amountCent()));
    }

    @Transactional
    public void voidDebt(String sid, Long debtId, DebtVoidRequest req) {
        PlayerView player = requirePlayer(sid);
        DebtEntity debt = debtMapper.lock(debtId, player.tenantId, player.storeId);
        if (debt == null || !debt.playerId.equals(player.id)) throw new BusinessException(ErrorCode.NOT_FOUND, "欠费不存在");
        if (debt.status != 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "欠费已处理");
        debt.status = 2;
        debtMapper.updateById(debt);
        debtLog(player, debt, "VOID", 0L, req.reason());
        auditService.record("ASSET_DEBT_VOID", "PLAYER", player.id, 2, Map.of("debtId", debt.id, "reason", req.reason()));
    }

    public List<WalletLogEntity> walletLogs(String sid, int page, int pageSize) {
        PlayerView player = requirePlayer(sid);
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        return walletLogMapper.page(player.tenantId, player.storeId, player.id, (p - 1) * size, size);
    }

    public List<ItemLogEntity> itemLogs(String sid, int page, int pageSize) {
        PlayerView player = requirePlayer(sid);
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        return itemLogMapper.page(player.tenantId, player.storeId, player.id, (p - 1) * size, size);
    }

    /** 比赛/订单等业务扣券；不经过 Controller，必须在调用方事务内。 */
    @Transactional
    public void consumeItemForBiz(Long tenantId, Long storeId, Long playerId, Long itemId, long qty,
                                  String bizType, String bizId, String idemKey, String remark) {
        if (qty <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "数量必须大于 0");
        ItemEntity item = itemMapper.findOne(itemId, tenantId, storeId);
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "商品/道具不存在");
        ItemLogEntity exists = itemLogMapper.findByIdem(idemKey);
        if (exists != null) {
            if (!exists.playerId.equals(playerId)) throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键冲突");
            return;
        }
        List<ItemBatchEntity> batches = itemBatchMapper.lockUsable(tenantId, storeId, playerId, itemId);
        long remaining = qty;
        Long batchId = null;
        for (ItemBatchEntity batch : batches) {
            if (remaining <= 0) break;
            long take = Math.min(batch.remaining, remaining);
            if (itemBatchMapper.consume(batch.id, take) == 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "券卡扣减失败");
            if (batchId == null) batchId = batch.id;
            remaining -= take;
        }
        if (remaining > 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "券卡余额不足");
        ItemLogEntity log = new ItemLogEntity();
        log.tenantId = tenantId; log.storeId = storeId; log.playerId = playerId;
        log.itemId = itemId; log.batchId = batchId; log.changeQty = -qty;
        log.bizType = bizType; log.bizId = bizId; log.operatorId = TenantContext.userId();
        log.remark = remark; log.idempotencyKey = idemKey;
        itemLogMapper.insert(log);
    }

    /** 比赛奖励/补偿发券；必须在调用方事务内。 */
    @Transactional
    public void grantItemForBiz(Long tenantId, Long storeId, Long playerId, Long itemId, long qty,
                                String bizType, String bizId, String idemKey, String remark, Integer expireDays) {
        if (qty <= 0) return;
        ItemEntity item = itemMapper.findOne(itemId, tenantId, storeId);
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "奖励道具不存在");
        ItemLogEntity exists = itemLogMapper.findByIdem(idemKey);
        if (exists != null) return;
        ItemBatchEntity batch = new ItemBatchEntity();
        batch.tenantId = tenantId; batch.storeId = storeId; batch.playerId = playerId;
        batch.itemId = itemId; batch.quantity = qty; batch.remaining = qty;
        batch.batchNo = "BIZ-" + bizId; batch.expireAt = expireDays == null || expireDays <= 0 ? null : LocalDateTime.now().plusDays(expireDays);
        itemBatchMapper.insert(batch);
        ItemLogEntity log = new ItemLogEntity();
        log.tenantId = tenantId; log.storeId = storeId; log.playerId = playerId;
        log.itemId = itemId; log.batchId = batch.id; log.changeQty = qty;
        log.bizType = bizType; log.bizId = bizId; log.operatorId = TenantContext.userId();
        log.remark = remark; log.idempotencyKey = idemKey;
        itemLogMapper.insert(log);
    }

    /** 订单/业务扣余额：先本金、后赠金；写 ORDER/REFUND 流水。 */
    @Transactional
    public void debitWalletForBiz(Long tenantId, Long storeId, Long playerId, long amountCent,
                                  String bizType, String bizId, String idemKey, String remark) {
        if (amountCent <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "金额必须大于 0");
        WalletLogEntity exists = walletLogMapper.findByIdem(idemKey);
        if (exists != null) return;
        WalletEntity wallet = walletMapper.findForUpdate(tenantId, storeId, playerId);
        if (wallet == null) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "玩家钱包不存在");
        if (wallet.principalCent + wallet.bonusCent < amountCent) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "余额不足");
        long principal = Math.min(wallet.principalCent, amountCent);
        long bonus = amountCent - principal;
        if (bonus > 0) consumeBonus(tenantId, storeId, playerId, bonus);
        wallet.principalCent -= principal; wallet.bonusCent -= bonus;
        wallet.version = wallet.version == null ? 1 : wallet.version + 1;
        walletMapper.updateById(wallet);
        WalletLogEntity log = new WalletLogEntity();
        log.tenantId = tenantId; log.storeId = storeId; log.playerId = playerId;
        log.bizType = bizType; log.bizId = bizId; log.direction = 2; log.amountCent = amountCent;
        log.principalAfter = wallet.principalCent; log.bonusAfter = wallet.bonusCent;
        log.operatorId = TenantContext.userId(); log.remark = remark; log.idempotencyKey = idemKey;
        try { walletLogMapper.insert(log); } catch (DuplicateKeyException ignored) { }
    }

    /** 订单退款/业务入账。 */
    @Transactional
    public void creditWalletForBiz(Long tenantId, Long storeId, Long playerId, long principalCent, long bonusCent,
                                   String bizType, String bizId, String idemKey, String remark, Integer bonusDays) {
        if (principalCent < 0 || bonusCent < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "金额不能为负");
        WalletLogEntity exists = walletLogMapper.findByIdem(idemKey);
        if (exists != null) return;
        WalletEntity wallet = walletMapper.findForUpdate(tenantId, storeId, playerId);
        if (wallet == null) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "玩家钱包不存在");
        wallet.principalCent += principalCent; wallet.bonusCent += bonusCent;
        wallet.version = wallet.version == null ? 1 : wallet.version + 1;
        walletMapper.updateById(wallet);
        if (bonusCent > 0) {
            BonusBatchEntity batch = new BonusBatchEntity();
            batch.tenantId = tenantId; batch.storeId = storeId; batch.playerId = playerId;
            batch.amountCent = bonusCent; batch.remainingCent = bonusCent; batch.source = bizType;
            batch.expireAt = bonusDays == null || bonusDays <= 0 ? null : LocalDateTime.now().plusDays(bonusDays);
            bonusBatchMapper.insert(batch);
        }
        WalletLogEntity log = new WalletLogEntity();
        log.tenantId = tenantId; log.storeId = storeId; log.playerId = playerId;
        log.bizType = bizType; log.bizId = bizId; log.direction = 1; log.amountCent = principalCent + bonusCent;
        log.principalAfter = wallet.principalCent; log.bonusAfter = wallet.bonusCent;
        log.operatorId = TenantContext.userId(); log.remark = remark; log.idempotencyKey = idemKey;
        try { walletLogMapper.insert(log); } catch (DuplicateKeyException ignored) { }
    }

    private void consumeBonus(Long tenantId, Long storeId, Long playerId, long amount) {
        long remaining = amount;
        for (BonusBatchEntity batch : bonusBatchMapper.listUsable(tenantId, storeId, playerId)) {
            if (remaining <= 0) break;
            long take = Math.min(batch.remainingCent, remaining);
            if (bonusBatchMapper.consume(batch.id, take) == 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "赠金扣减失败");
            remaining -= take;
        }
        if (remaining > 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "赠金批次不足");
    }

    /** 比赛欠费；必须在调用方事务内。 */
    @Transactional
    public DebtEntity createDebtForBiz(Long tenantId, Long storeId, Long playerId, long amountCent,
                                       String bizType, String bizId, String remark) {
        DebtEntity debt = new DebtEntity();
        debt.tenantId = tenantId; debt.storeId = storeId; debt.playerId = playerId;
        debt.bizType = bizType; debt.bizId = bizId; debt.amountCent = amountCent;
        debt.paidCent = 0L; debt.status = 0; debt.remark = remark;
        debtMapper.insert(debt);
        DebtLogEntity log = new DebtLogEntity();
        log.tenantId = tenantId; log.storeId = storeId; log.debtId = debt.id; log.playerId = playerId;
        log.action = "CREATE"; log.changeCent = amountCent; log.operatorId = TenantContext.userId(); log.remark = remark;
        debtLogMapper.insert(log);
        return debt;
    }

    private void createBonusBatch(PlayerView player, long amount, String source, Integer days) {
        BonusBatchEntity batch = new BonusBatchEntity();
        batch.tenantId = player.tenantId;
        batch.storeId = player.storeId;
        batch.playerId = player.id;
        batch.amountCent = amount;
        batch.remainingCent = amount;
        batch.source = source;
        batch.expireAt = days == null || days <= 0 ? null : LocalDateTime.now().plusDays(days);
        bonusBatchMapper.insert(batch);
    }

    private void consumeBonus(PlayerView player, long amount) {
        long remaining = amount;
        for (BonusBatchEntity batch : bonusBatchMapper.listUsable(player.tenantId, player.storeId, player.id)) {
            if (remaining <= 0) break;
            long take = Math.min(batch.remainingCent, remaining);
            if (bonusBatchMapper.consume(batch.id, take) == 0) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "赠金批次扣减失败，请重试");
            }
            remaining -= take;
        }
        if (remaining > 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "赠金批次不足");
    }

    private WalletEntity lockWallet(PlayerView player) {
        WalletEntity wallet = walletMapper.findForUpdate(player.tenantId, player.storeId, player.id);
        if (wallet == null) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "玩家钱包不存在");
        return wallet;
    }

    private WalletEntity wallet(Long playerId) {
        WalletEntity wallet = walletMapper.find(TenantContext.tenantId(), TenantContext.storeId(), playerId);
        if (wallet == null) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "玩家钱包不存在");
        return wallet;
    }

    private PlayerView requirePlayer(String sid) {
        PlayerView player = playerMapper.findBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return player;
    }

    private void debtLog(PlayerView player, DebtEntity debt, String action, long change, String remark) {
        DebtLogEntity log = new DebtLogEntity();
        log.tenantId = player.tenantId;
        log.storeId = player.storeId;
        log.debtId = debt.id;
        log.playerId = player.id;
        log.action = action;
        log.changeCent = change;
        log.operatorId = TenantContext.userId();
        log.remark = remark;
        debtLogMapper.insert(log);
    }

    private void requireIdem(String key) {
        if (key == null || key.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        if (key.length() > 80) throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 过长");
    }

    private PlayerVO toVO(PlayerView p) {
        return new PlayerVO(p.id, p.sid, p.customerId, p.name, p.phone, p.avatarUrl, p.status,
                p.specialScore, p.principalCent == null ? 0 : p.principalCent,
                p.bonusCent == null ? 0 : p.bonusCent, p.frozenCent == null ? 0 : p.frozenCent,
                p.createdAt == null ? null : p.createdAt.toString());
    }
}
