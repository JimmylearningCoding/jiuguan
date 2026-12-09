package com.somtop.modules.battle.domain;

import java.util.List;

public record BattleConfig(Long ticketItemId, Integer ticketQty, Long rebuyItemId, Integer rebuyQty,
                           Integer rebuyLimit, Integer rebuyIntervalMinutes, Boolean allowDebt,
                           Integer startingChips, List<RankReward> rankRewards) {
    public record RankReward(Integer rank, Long itemId, Integer qty, Integer expireDays) {}
    public int ticketQtyOrDefault() { return ticketQty == null ? 1 : ticketQty; }
    public int rebuyQtyOrDefault() { return rebuyQty == null ? 1 : rebuyQty; }
    public int rebuyLimitOrDefault() { return rebuyLimit == null ? 0 : rebuyLimit; }
    public boolean allowDebtOrDefault() { return Boolean.TRUE.equals(allowDebt); }
}
