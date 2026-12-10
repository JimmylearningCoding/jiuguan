package com.somtop.modules.item.application;

import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.api.dto.CatalogDtos.ItemRequest;
import com.somtop.modules.item.api.dto.CatalogDtos.SkuInput;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.infrastructure.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DrinkCardConfigurationTest {
    @AfterEach void tearDown() { TenantContext.clear(); }

    @Test void requiresEnabledLocalDrinkCardAndPositiveUnits() {
        TenantContext.set(new TenantInfo(1L, 11L, 7L, "admin", 7L));
        ItemMapper items = mock(ItemMapper.class);
        CatalogService service = new CatalogService(mock(CategoryMapper.class), items, mock(SkuMapper.class),
                mock(ComponentMapper.class), mock(AuditService.class), mock(JdbcTemplate.class));
        ItemEntity card = new ItemEntity(); card.id = 1003L; card.itemType = "DRINK_CARD"; card.sellStatus = 1;
        when(items.findOne(1003L, 1L, 11L)).thenReturn(card);

        assertThrows(BusinessException.class, () -> service.createItem(request(null, 1000L)));
        assertThrows(BusinessException.class, () -> service.createItem(request(1003L, 0L)));
        assertThrows(BusinessException.class, () -> service.createItem(request(99L, 1000L)));
        verify(items, never()).insert(any(ItemEntity.class));
        // 250 Units = 0.25 张；价格由商家配置，不限定半张的粒度。
        assertDoesNotThrow(() -> service.createItem(request(1003L, 250L)));
        verify(items).insert(any(ItemEntity.class));
    }

    private ItemRequest request(Long cardId, Long units) {
        return new ItemRequest("PRODUCT", null, "测试饮品", "杯", null, null, 1, 0, 0,
                List.of(new SkuInput("TEST", null, 999999L, units, cardId)), List.of(), List.of());
    }
}
