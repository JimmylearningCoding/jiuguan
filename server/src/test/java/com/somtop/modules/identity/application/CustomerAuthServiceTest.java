package com.somtop.modules.identity.application;

import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.modules.identity.domain.CustomerEntity;
import com.somtop.modules.identity.infrastructure.CustomerMapper;
import com.somtop.modules.player.application.PlayerService;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.domain.TenantEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import com.somtop.modules.tenant.infrastructure.TenantMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerAuthServiceTest {
    @Mock StoreMapper storeMapper;
    @Mock TenantMapper tenantMapper;
    @Mock CustomerMapper customerMapper;
    @Mock SmsCodeService smsCodeService;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock PlayerService playerService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> redisValues;
    CustomerAuthService service;

    @BeforeEach
    void setUp() {
        service = new CustomerAuthService(storeMapper, tenantMapper, customerMapper, smsCodeService, jwtService, refreshTokenService, playerService, passwordEncoder, redis);
    }

    @Test
    void directCustomerEntryListsStoresForTheCurrentStarRiverTenant() {
        TenantEntity tenant = new TenantEntity();
        tenant.id = 1L;
        tenant.status = 1;
        StoreEntity store = new StoreEntity();
        store.id = 11L;
        store.name = "星河酒馆";
        store.status = 1;
        when(tenantMapper.findByCode("starriver")).thenReturn(tenant);
        when(storeMapper.listByTenant(1L)).thenReturn(List.of(store));

        assertEquals(List.of(11L), service.stores(null, null).stream().map(s -> s.id()).toList());
        verify(tenantMapper, never()).findByCode("somtop");
    }

    @Test
    void customerLoginTouchesStoreScopedLastLogin() {
        CustomerEntity customer = new CustomerEntity();
        customer.id = 9L; customer.tenantId = 1L; customer.phone = "13800000000";
        customer.nickname = "顾客"; customer.status = 1; customer.registrationCompleted = 1;
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(smsCodeService.verify(1L, "13800000000", "123456")).thenReturn(true);
        when(customerMapper.findByPhone(1L, "13800000000")).thenReturn(customer);
        when(jwtService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), anySet(), isNull(), eq(1800L))).thenReturn("access");
        when(refreshTokenService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), any())).thenReturn("refresh");

        var result = service.login(11L, "13800000000", "123456");

        assertEquals("access", result.session().accessToken());
        verify(customerMapper).touchLogin(9L);
        verify(playerService).touchCustomerStoreLogin(1L, 11L, 9L);
    }

    @Test
    void customerCanSwitchWithinSameTenant() {
        JwtUser principal = new JwtUser("9", 1L, 11L, "customer", Set.of("customer:self"), null, "old-jti");
        CustomerEntity customer = new CustomerEntity(); customer.id = 9L; customer.tenantId = 1L; customer.phone = "13800000000"; customer.status = 1;
        StoreEntity target = new StoreEntity(); target.id = 12L; target.tenantId = 1L; target.status = 1;
        when(customerMapper.selectById(9L)).thenReturn(customer);
        when(storeMapper.findByIdIgnoreTenant(12L)).thenReturn(target);
        when(jwtService.issue(eq("9"), eq(1L), eq(12L), eq("customer"), anySet(), isNull(), eq(1800L))).thenReturn("new-access");
        when(refreshTokenService.issue(eq("9"), eq(1L), eq(12L), eq("customer"), any())).thenReturn("new-refresh");

        var result = service.switchStore(principal, 12L);

        assertEquals("new-access", result.accessToken());
        verify(jwtService).issue("9", 1L, 12L, "customer", Set.of("customer:self"), null, 1800L);
    }

    @Test
    void customerCannotSwitchAcrossTenants() {
        JwtUser principal = new JwtUser("9", 1L, 11L, "customer", Set.of("customer:self"), null, "old-jti");
        CustomerEntity customer = new CustomerEntity(); customer.id = 9L; customer.tenantId = 1L; customer.status = 1;
        StoreEntity target = new StoreEntity(); target.id = 22L; target.tenantId = 2L; target.status = 1;
        when(customerMapper.selectById(9L)).thenReturn(customer);
        when(storeMapper.findByIdIgnoreTenant(22L)).thenReturn(target);

        assertThrows(BusinessException.class, () -> service.switchStore(principal, 22L));
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    void refreshRotatesCustomerSessionForSameStore() {
        CustomerEntity customer = new CustomerEntity();
        customer.id = 9L; customer.tenantId = 1L; customer.phone = "13800000000";
        customer.nickname = "顾客"; customer.status = 1;
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(refreshTokenService.consume("old")).thenReturn(new RefreshTokenService.Session("9", 1L, 11L, "customer"));
        when(customerMapper.selectById(9L)).thenReturn(customer);
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(jwtService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), anySet(), isNull(), eq(1800L))).thenReturn("access");
        when(refreshTokenService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), any())).thenReturn("next");

        var result = service.refresh("old");

        assertEquals("access", result.accessToken());
        assertEquals("next", result.refreshToken());
        verify(refreshTokenService).consume("old");
    }

    @Test
    void refreshRejectsStaffCookieWithoutIssuingCustomerToken() {
        when(refreshTokenService.consume("staff")).thenReturn(new RefreshTokenService.Session("9", 1L, 11L, "dealer"));
        assertThrows(BusinessException.class, () -> service.refresh("staff"));
        verifyNoInteractions(jwtService, customerMapper, storeMapper);
    }

    @Test
    void staffTokenCannotReadCustomerIdentityEvenIfNumericIdMatches() {
        JwtUser staff = new JwtUser("9", 1L, 11L, "dealer", Set.of("dealer:battle"), null, "jti");
        assertThrows(BusinessException.class, () -> service.me(staff));
        verifyNoInteractions(customerMapper);
    }

    @Test
    void passwordLoginIssuesSessionForExistingCustomer() {
        CustomerEntity customer = new CustomerEntity();
        customer.id = 9L; customer.tenantId = 1L; customer.phone = "13800000000";
        customer.nickname = "顾客"; customer.status = 1; customer.registrationCompleted = 1;
        customer.passwordHash = "hash";
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(redis.opsForValue()).thenReturn(redisValues);
        when(customerMapper.findByPhone(1L, "13800000000")).thenReturn(customer);
        when(passwordEncoder.matches("Secret123", "hash")).thenReturn(true);
        when(jwtService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), anySet(), isNull(), eq(1800L))).thenReturn("access");
        when(refreshTokenService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), any())).thenReturn("refresh");

        var result = service.passwordLogin(11L, "13800000000", "Secret123");

        assertEquals("access", result.session().accessToken());
        verify(customerMapper).touchLogin(9L);
        verify(playerService).touchCustomerStoreLogin(1L, 11L, 9L);
    }

    @Test
    void passwordLoginRejectsWrongOrMissingPassword() {
        CustomerEntity customer = new CustomerEntity();
        customer.id = 9L; customer.tenantId = 1L; customer.phone = "13800000000";
        customer.passwordHash = "hash"; customer.status = 1; customer.registrationCompleted = 1;
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(redis.opsForValue()).thenReturn(redisValues);
        when(customerMapper.findByPhone(1L, "13800000000")).thenReturn(customer);
        when(passwordEncoder.matches("bad", "hash")).thenReturn(false);
        when(redisValues.increment(anyString())).thenReturn(1L);
        assertThrows(BusinessException.class, () -> service.passwordLogin(11L, "13800000000", "bad"));
        verify(customerMapper, never()).touchLogin(anyLong());
    }

    @Test
    void customerCanSetPasswordForCurrentSession() {
        JwtUser principal = new JwtUser("9", 1L, 11L, "customer", Set.of("customer:self"), null, "jti");
        CustomerEntity customer = new CustomerEntity(); customer.id = 9L; customer.tenantId = 1L; customer.status = 1;
        when(customerMapper.selectById(9L)).thenReturn(customer);
        when(passwordEncoder.encode("Secret123")).thenReturn("encoded");
        java.util.Map<String, Object> result = service.setPassword(principal, "Secret123");
        assertEquals(true, result.get("passwordSet"));
        verify(customerMapper).updatePassword(9L, "encoded");
    }


    @Test
    void passwordLoginIsRateLimitedAfterFiveFailures() {
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(redis.opsForValue()).thenReturn(redisValues);
        when(redisValues.get(anyString())).thenReturn("5");
        assertThrows(BusinessException.class, () -> service.passwordLogin(11L, "13800000000", "bad"));
        verifyNoInteractions(customerMapper);
    }
    @Test
    void registerRequiresValidPasswordAndStoresHash() {
        CustomerEntity customer = new CustomerEntity(); customer.id = 9L; customer.tenantId = 1L;
        customer.phone = "13800000000"; customer.status = 1; customer.registrationCompleted = 0;
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(jwtService.parse("reg-token")).thenReturn(new JwtUser("9", 1L, 11L, "customer_register", Set.of("customer:register"), null, "jti"));
        when(customerMapper.selectById(9L)).thenReturn(customer);
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(passwordEncoder.encode("Secret123")).thenReturn("hash");
        when(customerMapper.completeRegistration(9L, "顾客", "/default-avatar.svg", "hash")).thenReturn(1);
        when(jwtService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), anySet(), isNull(), eq(1800L))).thenReturn("access");
        when(refreshTokenService.issue(eq("9"), eq(1L), eq(11L), eq("customer"), any())).thenReturn("refresh");

        var result = service.register("reg-token", "顾客", "", true, "Secret123");

        assertEquals("access", result.accessToken());
        verify(customerMapper).completeRegistration(9L, "顾客", "/default-avatar.svg", "hash");
        verify(passwordEncoder).encode("Secret123");
        assertEquals("hash", customer.passwordHash);
    }

    @Test
    void registerRejectsWeakPasswordBeforeCreatingSession() {
        assertThrows(BusinessException.class, () -> service.register("reg-token", "顾客", "", true, "123456"));
        verifyNoInteractions(customerMapper, jwtService);
    }

    @Test
    void directRegistrationCreatesFreshPlayerWithoutSms() {
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(passwordEncoder.encode("Example123")).thenReturn("hash");
        when(customerMapper.insertPasswordCustomer(any())).thenAnswer(call -> {
            CustomerEntity c = call.getArgument(0);
            assertEquals("hash", c.passwordHash);
            assertEquals(1, c.passwordOnly);
            c.id = 9L;
            return 1;
        });
        var session = service.passwordRegister(11L, "19900001234", "Example123", true);
        assertEquals(9L, session.customer().id());
        verify(playerService).ensureCustomerPlayer(1L, 11L, 9L, "19900001234", "顾客1234", "/default-avatar.svg");
        verifyNoInteractions(smsCodeService);
    }

    @Test
    void directRegistrationRejectsReservedPhonesWeakPasswordsAndMissingConsent() {
        StoreEntity store = new StoreEntity(); store.id = 11L; store.tenantId = 1L; store.status = 1;
        when(storeMapper.findByIdIgnoreTenant(11L)).thenReturn(store);
        when(customerMapper.phoneReserved(1L, "19900001234")).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.passwordRegister(11L, "19900001234", "Example123", false));
        assertThrows(BusinessException.class, () -> service.passwordRegister(11L, "19900001234", "weak", true));
        assertThrows(BusinessException.class, () -> service.passwordRegister(11L, "19900001234", "Example123", true));
        verify(customerMapper, never()).insertPasswordCustomer(any());
        verifyNoInteractions(playerService, passwordEncoder, smsCodeService);
    }

    @Test
    void confirmationUsesOnlySessionPhoneAndNeedsBothFactors() {
        JwtUser user = new JwtUser("9", 1L, 11L, "customer", Set.of("customer:self"), null, "jti");
        CustomerEntity c = new CustomerEntity();
        c.id = 9L; c.tenantId = 1L; c.status = 1; c.passwordOnly = 1;
        c.phone = "19900001234"; c.passwordHash = "hash";
        when(customerMapper.selectById(9L)).thenReturn(c);
        assertThrows(BusinessException.class, () -> service.sendConfirmation(user, 11L, "19900001235"));
        assertThrows(BusinessException.class, () -> service.sendConfirmation(user, 12L, c.phone));
        verifyNoInteractions(smsCodeService);
        when(smsCodeService.verifyConfirmation(1L, 9L, c.phone, "000000")).thenReturn(false);
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);
        when(smsCodeService.verifyConfirmation(1L, 9L, c.phone, "123456")).thenReturn(true);
        when(passwordEncoder.matches("correct", "hash")).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.confirmPhone(user, "correct", "000000"));
        assertThrows(BusinessException.class, () -> service.confirmPhone(user, "wrong", "123456"));
        verify(customerMapper, never()).confirmPhone(any());
        when(customerMapper.confirmPhone(c)).thenReturn(1);
        service.confirmPhone(user, "correct", "123456");
        verify(customerMapper).confirmPhone(c);
        c.passwordOnly = 0;
        assertThrows(BusinessException.class, () -> service.confirmPhone(user, "correct", "123456"));
        verifyNoInteractions(playerService);
    }
}
