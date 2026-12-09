package com.somtop.common.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotpServiceTest {
    @Test
    void rfc6238Vector() {
        TotpService service = new TotpService("123456", false);
        // RFC 6238 test key "12345678901234567890" -> Base32; T=59 => 94287082 (8位)
        String code = service.generate("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", 59L / 30);
        assertEquals("287082", code);
    }

    @Test
    void localBypassOnlyWhenEnabled() {
        TotpService bypass = new TotpService("123456", true);
        assertTrue(bypass.verify("JBSWY3DPEHPK3PXP", "123456"));
        TotpService strict = new TotpService("123456", false);
        assertFalse(strict.verify("JBSWY3DPEHPK3PXP", "123456"));
    }
}
