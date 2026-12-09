package com.somtop.common.security;

import java.util.Set;

public record JwtUser(String userId, Long tenantId, Long storeId, String audience,
                      Set<String> permissions, Long actorId, String jti) {
}
