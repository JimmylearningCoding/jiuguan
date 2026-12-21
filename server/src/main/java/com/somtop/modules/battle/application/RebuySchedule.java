package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.battle.api.dto.BattleDtos.RebuyOffer;
import com.somtop.modules.battle.application.BattleClockService.State;

final class RebuySchedule {
    private RebuySchedule() {}

    static boolean tiered(JsonNode config) {
        return "LEVELS".equals(config.path("chipConfig").path("rebuyMode").asText());
    }

    static int validate(JsonNode config, int levels) {
        JsonNode mode = config.path("chipConfig").path("rebuyMode");
        if (!mode.isMissingNode() && !"FIXED".equals(mode.asText()) && !"LEVELS".equals(mode.asText())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Rebuy 发码模式无效");
        }
        if (!tiered(config)) return 0;
        JsonNode tiers = tiers(config);
        if (!config.path("gameCard").isObject() || !tiers.isArray() || tiers.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "按级别发码需要配置游戏卡和至少一档 Rebuy");
        }
        int previousEnd = 0;
        int index = 0;
        for (JsonNode tier : tiers) {
            index++;
            JsonNode start = tier.path("fromLevel"), end = tier.path("toLevel"), chips = tier.path("chips");
            if (!start.isIntegralNumber() || !start.canConvertToInt() || !end.isIntegralNumber() || !end.canConvertToInt()
                    || start.asInt() < 1 || end.asInt() > levels || end.asInt() < start.asInt()
                    || !chips.isIntegralNumber() || !chips.canConvertToLong() || chips.asLong() <= 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Rebuy 第 " + index + " 档须选择有效级别和正整数筹码");
            }
            if (previousEnd > 0 && start.asInt() != previousEnd + 1) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Rebuy 第 " + (index - 1) + " 档与第 " + index + " 档必须连续且不能重叠");
            }
            previousEnd = end.asInt();
        }
        return previousEnd;
    }

    static RebuyOffer offer(JsonNode config, State state) {
        if (state == null || state.current() == null
                || (!"RUNNING".equals(state.phase()) && !"PAUSED".equals(state.phase()))) {
            return new RebuyOffer(0, 0);
        }
        int level = state.current().level();
        JsonNode tiers = tiers(config);
        if ("BREAK".equals(state.current().kind())) {
            for (int i = 0; i < state.stageIndex(); i++) {
                if (!"BREAK".equalsIgnoreCase(config.path("blind").path(i).path("kind").asText())) level++;
            }
            // The final eligible blind has already ended, even if a break follows it.
            if (level >= tiers.path(tiers.size() - 1).path("toLevel").asInt()) return new RebuyOffer(level, 0);
        }
        for (JsonNode tier : tiers) {
            if (level >= tier.path("fromLevel").asInt() && level <= tier.path("toLevel").asInt()) {
                return new RebuyOffer(level, tier.path("chips").asLong());
            }
        }
        return new RebuyOffer(level, 0);
    }

    private static JsonNode tiers(JsonNode config) {
        return config.path("chipConfig").path("rebuyTiers");
    }
}
