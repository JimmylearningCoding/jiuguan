package com.somtop.modules.asset.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.modules.asset.domain.ItemBatchView;
import com.somtop.modules.asset.domain.WalletEntity;
import com.somtop.modules.asset.infrastructure.*;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.infrastructure.ItemMapper;
import com.somtop.modules.item.infrastructure.RechargeTierMapper;
import com.somtop.modules.player.api.dto.PlayerDtos.AssetSummary;
import com.somtop.modules.player.domain.PlayerView;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssetServiceTest {
    @Mock PlayerMapper playerMapper;
    @Mock WalletMapper walletMapper;
    @Mock WalletLogMapper walletLogMapper;
    @Mock BonusBatchMapper bonusBatchMapper;
    @Mock ItemBatchMapper itemBatchMapper;
    @Mock ItemLogMapper itemLogMapper;
    @Mock DebtMapper debtMapper;
    @Mock DebtLogMapper debtLogMapper;
    @Mock ItemMapper itemMapper;
    @Mock RechargeTierMapper tierMapper;
    @Mock AuditService auditService;
    AssetService service;

    @BeforeEach
    void setUp() {
        service = new AssetService(playerMapper, walletMapper, walletLogMapper, bonusBatchMapper, itemBatchMapper,
                itemLogMapper, debtMapper, debtLogMapper, itemMapper, tierMapper, auditService);
        TenantContext.set(new TenantInfo(1L, 11L, 9L, "admin", null));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void summaryReturnsTodayGameCardUsageForPlayer() {
        PlayerView player = new PlayerView();
        player.id = 10L; player.tenantId = 1L; player.storeId = 11L;
        player.sid = "P7343312507733"; player.name = "hzmTest"; player.status = 1;
        WalletEntity wallet = new WalletEntity();
        wallet.id = 1L; wallet.principalCent = 0L; wallet.bonusCent = 0L;
        when(playerMapper.findBySid(1L, 11L, "P7343312507733")).thenReturn(player);
        when(walletMapper.find(1L, 11L, 10L)).thenReturn(wallet);
        when(bonusBatchMapper.listUsable(1L, 11L, 10L)).thenReturn(List.of());
        when(itemBatchMapper.listUsable(1L, 11L, 10L)).thenReturn(List.of());
        when(debtMapper.listByPlayer(1L, 11L, 10L)).thenReturn(List.of());
        when(itemLogMapper.todayGameCardUsed(eq(1L), eq(11L), eq(10L), any(), any())).thenReturn(3L);

        AssetSummary summary = service.summary("P7343312507733");

        assertEquals(3L, summary.todayGameCardUsedCount());
        verify(itemLogMapper).todayGameCardUsed(eq(1L), eq(11L), eq(10L), any(), any());
    }

    @Test
    void updateItemBatchExpirySetsEndOfDayAndAudits() {
        PlayerView player = new PlayerView();
        player.id = 10L; player.tenantId = 1L; player.storeId = 11L;
        player.sid = "P7343312507733"; player.name = "hzmTest"; player.status = 1;
        WalletEntity wallet = new WalletEntity();
        wallet.id = 1L; wallet.principalCent = 0L; wallet.bonusCent = 0L;
        ItemBatchView batch = new ItemBatchView();
        batch.id = 39L; batch.itemId = 1201L; batch.itemName = "游戏卡";
        batch.itemType = "GAME_CARD"; batch.batchNo = "ADJ-BATCH";
        when(playerMapper.findBySid(1L, 11L, "P7343312507733")).thenReturn(player);
        when(itemBatchMapper.findEditable(1L, 11L, 10L, 39L)).thenReturn(batch);
        when(itemBatchMapper.updateExpiry(eq(1L), eq(11L), eq(10L), eq(39L), eq(LocalDateTime.of(2027, 1, 31, 23, 59, 59)))).thenReturn(1);
        when(walletMapper.find(1L, 11L, 10L)).thenReturn(wallet);
        when(bonusBatchMapper.listUsable(1L, 11L, 10L)).thenReturn(List.of());
        when(itemBatchMapper.listUsable(1L, 11L, 10L)).thenReturn(List.of());
        when(debtMapper.listByPlayer(1L, 11L, 10L)).thenReturn(List.of());

        service.updateItemBatchExpiry("P7343312507733", 39L, "2027-01-31");

        verify(itemBatchMapper).updateExpiry(1L, 11L, 10L, 39L, LocalDateTime.of(2027, 1, 31, 23, 59, 59));
        verify(auditService).record(eq("ASSET_ITEM_EXPIRY"), eq("PLAYER"), eq(10L), eq(2), anyMap());
    }
}
