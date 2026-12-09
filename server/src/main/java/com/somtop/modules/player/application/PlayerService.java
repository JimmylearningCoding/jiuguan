package com.somtop.modules.player.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.asset.domain.WalletEntity;
import com.somtop.modules.asset.infrastructure.WalletMapper;
import com.somtop.modules.player.api.dto.PlayerDtos.*;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.domain.PlayerView;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Map;

@Service
public class PlayerService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final PlayerMapper playerMapper;
    private final WalletMapper walletMapper;
    private final AuditService auditService;

    public PlayerService(PlayerMapper playerMapper, WalletMapper walletMapper, AuditService auditService) {
        this.playerMapper = playerMapper;
        this.walletMapper = walletMapper;
        this.auditService = auditService;
    }

    public PageResponse page(String keyword, int page, int pageSize) {
        int p = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Long tenantId = TenantContext.tenantId();
        Long storeId = TenantContext.storeId();
        List<PlayerVO> rows = playerMapper.page(tenantId, storeId, kw, (p - 1) * size, size).stream().map(this::toVO).toList();
        return new PageResponse(rows, playerMapper.count(tenantId, storeId, kw), p, size);
    }

    public PlayerView require(String sid) {
        PlayerView player = playerMapper.findBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return player;
    }

    @Transactional
    public PlayerVO create(String name, String phone, String avatarUrl) {
        Long tenantId = TenantContext.tenantId();
        Long storeId = TenantContext.storeId();
        String sid = nextSid(tenantId, storeId);
        PlayerEntity player = new PlayerEntity();
        player.tenantId = tenantId;
        player.storeId = storeId;
        player.sid = sid;
        player.name = name;
        player.phone = phone;
        player.avatarUrl = avatarUrl;
        player.status = 1;
        player.specialScore = 0;
        playerMapper.insert(player);

        WalletEntity wallet = new WalletEntity();
        wallet.tenantId = tenantId;
        wallet.storeId = storeId;
        wallet.playerId = player.id;
        wallet.principalCent = 0L;
        wallet.bonusCent = 0L;
        wallet.frozenCent = 0L;
        wallet.version = 1;
        walletMapper.insert(wallet);

        auditService.record("PLAYER_CREATE", "PLAYER", player.id, 1, Map.of("sid", sid, "name", name));
        return new PlayerVO(player.id, sid, null, name, phone, avatarUrl, 1, 0, 0L, 0L, 0L, null);
    }

    @Transactional
    public void update(String sid, String name, String phone, String avatarUrl, Integer status) {
        PlayerEntity player = playerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        if (name != null && !name.isBlank()) player.name = name;
        if (phone != null) player.phone = phone;
        if (avatarUrl != null) player.avatarUrl = avatarUrl;
        if (status != null) {
            if (status != 0 && status != 1) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法状态");
            player.status = status;
        }
        playerMapper.updateById(player);
        auditService.record("PLAYER_UPDATE", "PLAYER", player.id, 1, Map.of("sid", sid));
    }

    public PlayerEntity findEntity(String sid) {
        PlayerEntity player = playerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return player;
    }

    private String nextSid(Long tenantId, Long storeId) {
        for (int i = 0; i < 5; i++) {
            String sid = "P" + (System.currentTimeMillis() % 10_000_000_000L) + String.format("%03d", RANDOM.nextInt(1000));
            if (playerMapper.countBySid(tenantId, storeId, sid) == 0) return sid;
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "无法生成玩家 ID");
    }

    private PlayerVO toVO(PlayerView p) {
        return new PlayerVO(p.id, p.sid, p.customerId, p.name, p.phone, p.avatarUrl, p.status,
                p.specialScore, p.principalCent == null ? 0 : p.principalCent,
                p.bonusCent == null ? 0 : p.bonusCent, p.frozenCent == null ? 0 : p.frozenCent,
                p.createdAt == null ? null : p.createdAt.toString());
    }
}
