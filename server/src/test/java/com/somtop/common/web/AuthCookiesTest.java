package com.somtop.common.web;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class AuthCookiesTest {
    @Test
    void customerCookieDoesNotReplaceStaffCookie() {
        AuthCookies cookies = new AuthCookies(false);
        String staff = cookies.refresh("staff", Duration.ofDays(7)).toString();
        String customer = cookies.customerRefresh("customer", Duration.ofDays(30)).toString();
        assertTrue(staff.startsWith("somtop_refresh=staff;"));
        assertTrue(customer.startsWith("somtop_customer_refresh=customer;"));
        assertTrue(customer.contains("Path=/api/v1/customer"));
        assertTrue(cookies.clearCustomer().toString().startsWith("somtop_customer_refresh=;"));
    }
}
