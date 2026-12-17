package com.somtop.modules.item.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.api.dto.CatalogDtos.ItemRequest;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.infrastructure.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class CatalogGameCardProtectionTest {
    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void gameCardCannotBeRemovedOrHaveItsTypeChanged() {
        TenantContext.set(new TenantInfo(1L, 11L, 7L, "admin", 7L));
        ItemMapper items = mock(ItemMapper.class);
        ItemEntity gameCard = new ItemEntity();
        gameCard.id = 1201L;
        gameCard.itemType = "GAME_CARD";
        gameCard.sellStatus = 1;
        when(items.findOne(1201L, 1L, 11L)).thenReturn(gameCard);
        CatalogService service = new CatalogService(mock(CategoryMapper.class), items, mock(SkuMapper.class),
                mock(ComponentMapper.class), mock(AuditService.class), mock(JdbcTemplate.class));

        assertThrows(BusinessException.class, () -> service.disableItem(1201L));
        var typeChange = new ItemRequest("PRODUCT", null, "游戏卡", "张", null, null, 1, 0, 0,
                List.of(), List.of(), List.of());
        assertThrows(BusinessException.class, () -> service.updateItem(1201L, typeChange));
        var disable = new ItemRequest("GAME_CARD", null, "游戏卡", "张", null, null, 0, 0, 0,
                List.of(), List.of(), List.of());
        assertThrows(BusinessException.class, () -> service.updateItem(1201L, disable));
        verify(items, never()).updateById(any(ItemEntity.class));
    }
}
