package com.somtop.modules.item.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.api.dto.CatalogDtos.*;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.infrastructure.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class PackageConfigurationTest {
    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void rejectsLegacyTicketItemType() {
        TenantContext.set(new TenantInfo(1L, 11L, 7L, "admin", 7L));
        ItemMapper items = mock(ItemMapper.class);
        CatalogService service = new CatalogService(mock(CategoryMapper.class), items, mock(SkuMapper.class),
                mock(ComponentMapper.class), mock(AuditService.class), mock(JdbcTemplate.class));
        var legacyTicket = new ItemRequest("TICKET", null, "旧券商品", "张", null, null, 1, 0, 0,
                List.of(), List.of(), List.of());
        assertThrows(BusinessException.class, () -> service.createItem(legacyTicket));
        verify(items, never()).insert(any(ItemEntity.class));
    }

    @Test void rejectsLegacyTicketGiftAndCrossStoreGameCardBeforeWriting() {
        TenantContext.set(new TenantInfo(1L, 11L, 7L, "admin", 7L));
        ItemMapper items = mock(ItemMapper.class);
        CatalogService service = new CatalogService(mock(CategoryMapper.class), items, mock(SkuMapper.class),
                mock(ComponentMapper.class), mock(AuditService.class), mock(JdbcTemplate.class));
        ItemEntity ticket = new ItemEntity(); ticket.itemType = "TICKET";
        ItemEntity drink = new ItemEntity(); drink.itemType = "DRINK_CARD";
        when(items.findOne(10L, 1L, 11L)).thenReturn(ticket);
        when(items.findOne(12L, 1L, 11L)).thenReturn(drink);
        var price = List.of(new SkuInput("one", null, 10000L, null, null));
        var legacy = new ItemRequest("PACKAGE", null, "旧赠券套餐", "份", null, null, 1, 0, 0,
                price, List.of(new ComponentInput(10L, "TICKET", 1, null),
                        new ComponentInput(12L, "DRINK_CARD", 2, null)), List.of());
        assertThrows(BusinessException.class, () -> service.createItem(legacy));
        var crossStore = new ItemRequest("PACKAGE", null, "跨店道具套餐", "份", null, null, 1, 0, 0,
                price, List.of(new ComponentInput(99L, "GAME_CARD", 1, null),
                        new ComponentInput(12L, "DRINK_CARD", 2, null)), List.of());
        assertThrows(BusinessException.class, () -> service.createItem(crossStore));
        verify(items, never()).insert(any(ItemEntity.class));
    }
}
