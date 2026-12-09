package com.somtop.common.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionCheckerTest {
    @Test
    void matchesExactAndWildcards() {
        assertTrue(PermissionChecker.matches("*:*:*", "battle:settle"));
        assertTrue(PermissionChecker.matches("battle:*", "battle:settle"));
        assertTrue(PermissionChecker.matches("*:view", "store:view"));
        assertTrue(PermissionChecker.matches("store:view", "store:view"));
        assertFalse(PermissionChecker.matches("store:view", "store:update"));
        assertFalse(PermissionChecker.matches("battle:*", "order:view"));
    }
}
