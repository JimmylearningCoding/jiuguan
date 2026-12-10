package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.TemplateRequest;
import com.somtop.modules.battle.domain.BattleTemplateEntity;
import com.somtop.modules.battle.infrastructure.BoothMapper;
import com.somtop.modules.battle.infrastructure.RoomMapper;
import com.somtop.modules.battle.infrastructure.TemplateMapper;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.infrastructure.ItemMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BattleTemplateServiceTest {
    @Mock TemplateMapper templates;
    @Mock RoomMapper rooms;
    @Mock BoothMapper booths;
    @Mock AuditService audit;
    @Mock ItemMapper items;
    BattleTemplateService service;
    ObjectMapper json = new ObjectMapper();

    @BeforeEach void setUp() {
        TenantContext.set(new TenantInfo(1L, 2L, 3L, "staff", 3L));
        service = new BattleTemplateService(templates, rooms, booths, json, audit, items);
    }

    @AfterEach void cleanUp() { TenantContext.clear(); }

    @Test void mttRequiresValidGameCardAndQuantities() throws Exception {
        var missing = new TemplateRequest("MTT", null, 101, "MTT", "MULTI", 1, null);
        assertThrows(BusinessException.class, () -> service.create(missing));
        assertThrows(BusinessException.class, () -> service.create(new TemplateRequest("MTT", null, 101, "MTT", "MULTI", 1,
                json.readTree("{\"gameCard\":{\"itemId\":10,\"entryQty\":1,\"rebuyQty\":-1,\"addOnQty\":0}}"))));
        verify(templates, never()).insert(any(BattleTemplateEntity.class));
    }

    @Test void mttSnapshotRetainsConfiguredCardCostsAndMultiMode() throws Exception {
        ItemEntity card = new ItemEntity(); card.id = 10L; card.itemType = "TICKET";
        when(items.findOne(10L, 1L, 2L)).thenReturn(card);
        var req = new TemplateRequest("MTT", null, 101, "MTT", "MULTI", 1,
                json.readTree("{\"gameCard\":{\"itemId\":10,\"entryQty\":2,\"rebuyQty\":1,\"addOnQty\":3},\"chipConfig\":{\"initial\":20000,\"rebuyChips\":20000,\"addOnChips\":30000},\"liveEventRules\":{\"rebuyLimit\":2,\"addOnLimit\":1,\"rebuyCutoffMinutes\":120,\"addOnCutoffMinutes\":90}}"));
        var result = service.create(req);
        assertEquals("MULTI", result.tableMode());
        assertEquals(1, result.config().path("battleType").asInt());
        assertEquals(3, result.config().path("gameCard").path("addOnQty").asInt());
        assertEquals(1, result.config().path("liveEventRules").path("addOnLimit").asInt());
        assertEquals(90, result.config().path("liveEventRules").path("addOnCutoffMinutes").asInt());
        verify(templates).insertVersion(eq(1L), eq(2L), isNull(), eq(1), contains("\"addOnQty\":3"));
    }
}
