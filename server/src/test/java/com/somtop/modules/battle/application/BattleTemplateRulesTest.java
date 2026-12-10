package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.TemplateRequest;
import com.somtop.modules.battle.infrastructure.BoothMapper;
import com.somtop.modules.battle.infrastructure.RoomMapper;
import com.somtop.modules.battle.infrastructure.TemplateMapper;
import com.somtop.modules.item.infrastructure.ItemMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class BattleTemplateRulesTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final BattleTemplateService service = new BattleTemplateService(
            mock(TemplateMapper.class), mock(RoomMapper.class), mock(BoothMapper.class),
            mapper, mock(AuditService.class), mock(ItemMapper.class));

    @BeforeEach
    void setTenant() { TenantContext.set(new TenantInfo(1L, 2L, 3L, "ADMIN", 3L)); }

    @AfterEach
    void clearTenant() { TenantContext.clear(); }

    @Test
    void cutoffCountsBlindLevelsButNotBreaks() {
        ObjectNode config = config();
        ArrayNode blind = config.putArray("blind");
        blind.addObject().put("kind", "BLIND").put("sb", 100).put("bb", 200).put("ante", 0).put("dur", 20);
        blind.addObject().put("kind", "BREAK").put("dur", 10);
        blind.addObject().put("kind", "BLIND").put("sb", 200).put("bb", 400).put("ante", 50).put("dur", 20);
        config.putObject("liveEventRules").put("rebuyCutoffLevel", 2)
                .put("addOnCutoffLevel", 1).put("rebuyCutoffReminderEnabled", true);
        assertDoesNotThrow(() -> create(config));

        config.with("liveEventRules").put("rebuyCutoffLevel", 3);
        assertThrows(BusinessException.class, () -> create(config));
    }

    @Test
    void rewardRanksMustBeUnique() {
        ObjectNode config = config();
        ArrayNode rewards = config.putArray("rewardsByRank");
        rewards.addObject().put("rank", 1).put("score", 10).putArray("items")
                .addObject().put("itemId", 1003).put("count", 2);
        rewards.addObject().put("rank", 1).put("score", 5);
        assertThrows(BusinessException.class, () -> create(config));
    }

    @Test
    void rewardRanksCanBeSparseAndHaveMultiplePrizes() {
        ObjectNode config = config();
        ArrayNode rewards = config.putArray("rewardsByRank");
        ArrayNode firstPrizes = rewards.addObject().put("rank", 1).put("score", 20).putArray("items");
        firstPrizes.addObject().put("itemId", 1003).put("count", 2);
        firstPrizes.addObject().put("itemId", 1004).put("count", 1);
        rewards.addObject().put("rank", 3).put("score", 5).putArray("items");
        assertDoesNotThrow(() -> create(config));
    }

    private ObjectNode config() { return mapper.createObjectNode(); }

    private void create(ObjectNode config) {
        service.create(new TemplateRequest("测试模板", null, 1, "LEAGUE", "SINGLE", 1, config));
    }
}
