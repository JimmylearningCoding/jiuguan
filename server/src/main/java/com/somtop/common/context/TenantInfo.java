package com.somtop.common.context;

public record TenantInfo(Long tenantId, Long storeId, Long userId, String audience, Long actorId) {
}
