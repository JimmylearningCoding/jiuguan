package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.context.TenantInfo;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.common.security.PasswordPolicy;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.modules.identity.api.dto.AuthDtos.CustomerVO;
import com.somtop.modules.identity.api.dto.AuthDtos.StoreVO;
import com.somtop.modules.identity.domain.CustomerEntity;
import com.somtop.modules.identity.infrastructure.CustomerMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.domain.TenantEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import com.somtop.modules.tenant.infrastructure.TenantMapper;
import com.somtop.modules.player.application.PlayerService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CustomerAuthService {
    public record SessionResult(String accessToken, long expiresIn, String refreshToken, CustomerVO customer) {}
    public record LoginResult(SessionResult session, String registrationToken, CustomerVO customer) {}
    public record RegistrationIdentity(Long tenantId, Long storeId, Long customerId, CustomerEntity customer) {}

    private final StoreMapper storeMapper;
    private final TenantMapper tenantMapper;
    private final CustomerMapper customerMapper;
    private final SmsCodeService smsCodeService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final PlayerService playerService;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;
    private static final int PASSWORD_FAILURE_LIMIT = 5;

    @Value("${somtop.h5.public-entry-store-ids:}")
    private List<Long> publicEntryStoreIds = List.of();

    public CustomerAuthService(StoreMapper storeMapper, TenantMapper tenantMapper, CustomerMapper customerMapper,
                               SmsCodeService smsCodeService, JwtService jwtService,
                               RefreshTokenService refreshTokenService, PlayerService playerService,
                               PasswordEncoder passwordEncoder, StringRedisTemplate redis) {
        this.storeMapper = storeMapper;
        this.tenantMapper = tenantMapper;
        this.customerMapper = customerMapper;
        this.smsCodeService = smsCodeService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.playerService = playerService;
        this.passwordEncoder = passwordEncoder;
        this.redis = redis;
    }

    public String sendCode(Long storeId, String phone) {
        StoreEntity store = requireStore(storeId);
        return smsCodeService.send(store.tenantId, phone);
    }

    public LoginResult login(Long storeId, String phone, String code) {
        StoreEntity store = requireStore(storeId);
        if (!smsCodeService.verify(store.tenantId, phone, code)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "验证码错误或已过期");
        }
        CustomerEntity customer = customerMapper.findByPhone(store.tenantId, phone);
        if (customer == null) {
            customer = new CustomerEntity();
            customer.tenantId = store.tenantId;
            customer.phone = phone;
            customer.nickname = "顾客" + phone.substring(Math.max(0, phone.length() - 4));
            customer.status = 1;
            customer.registrationCompleted = 0;
            customerMapper.insertCustomer(customer);
            bindPlayerWithContext(store, customer);
            return registrationRequired(store, customer);
        }
        if (customer.status == null || customer.status != 1) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已停用");
        }
        if (Integer.valueOf(1).equals(customer.passwordOnly)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "该账号使用免短信注册，请使用密码登录或联系店员");
        }
        customerMapper.touchLogin(customer.id);
        bindPlayerWithContext(store, customer);
        playerService.touchCustomerStoreLogin(store.tenantId, store.id, customer.id);
        if (customer.registrationCompleted != null && customer.registrationCompleted == 0) {
            return registrationRequired(store, customer);
        }
        return new LoginResult(issueSession(store, customer), null,
                new CustomerVO(customer.id, customer.phone, customer.nickname, customer.avatarUrl, hasPassword(customer)));
    }

    @Transactional
    public SessionResult passwordRegister(Long storeId, String phone, String password, boolean agreed) {
        if (!agreed) throw new BusinessException(ErrorCode.BAD_REQUEST, "请先阅读并同意用户协议");
        PasswordPolicy.requireValid(password);
        StoreEntity store = requireStore(storeId);
        String reserved = "该手机号无法重复注册，请登录或联系店员";
        if (customerMapper.phoneReserved(store.tenantId, phone))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, reserved);
        CustomerEntity customer = new CustomerEntity();
        customer.tenantId = store.tenantId;
        customer.phone = phone;
        customer.nickname = "顾客" + phone.substring(phone.length() - 4);
        customer.avatarUrl = "/default-avatar.svg";
        customer.passwordHash = passwordEncoder.encode(password);
        customer.registrationCompleted = 1;
        customer.passwordOnly = 1;
        customer.status = 1;
        try {
            customerMapper.insertPasswordCustomer(customer);
        } catch (org.springframework.dao.DuplicateKeyException conflict) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, reserved);
        }
        bindPlayerWithContext(store, customer);
        playerService.touchCustomerStoreLogin(store.tenantId, store.id, customer.id);
        return issueSession(store, customer);
    }

    public LoginResult passwordLogin(Long storeId, String phone, String password) {
        StoreEntity store = requireStore(storeId);
        String failureKey = passwordFailureKey(store.tenantId, phone);
        String failures = redis.opsForValue().get(failureKey);
        if (failures != null) {
            try {
                if (Integer.parseInt(failures) >= PASSWORD_FAILURE_LIMIT) {
                    throw new BusinessException(ErrorCode.RATE_LIMITED, "密码错误次数过多，请 15 分钟后再试或使用验证码登录");
                }
            } catch (NumberFormatException ignored) { /* stale malformed key */ }
        }
        CustomerEntity customer = customerMapper.findByPhone(store.tenantId, phone);
        if (customer == null || customer.passwordHash == null || customer.passwordHash.isBlank()
                || !passwordEncoder.matches(password, customer.passwordHash)) {
            Long count = redis.opsForValue().increment(failureKey);
            if (count != null && count == 1) redis.expire(failureKey, Duration.ofMinutes(15));
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "手机号或密码错误；如未设置密码，请使用验证码登录");
        }
        redis.delete(failureKey);
        if (customer.status == null || customer.status != 1) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已停用");
        }
        if (customer.registrationCompleted == null || customer.registrationCompleted == 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号尚未完成注册，请使用验证码登录完成注册");
        }
        customerMapper.touchLogin(customer.id);
        bindPlayerWithContext(store, customer);
        playerService.touchCustomerStoreLogin(store.tenantId, store.id, customer.id);
        return new LoginResult(issueSession(store, customer), null,
                new CustomerVO(customer.id, customer.phone, customer.nickname, customer.avatarUrl, true));
    }

    private LoginResult registrationRequired(StoreEntity store, CustomerEntity customer) {
        String registrationToken = jwtService.issue(customer.id.toString(), store.tenantId, store.id,
                "customer_register", Set.of("customer:register"), null, 900);
        return new LoginResult(null, registrationToken,
                new CustomerVO(customer.id, customer.phone, customer.nickname, customer.avatarUrl, hasPassword(customer)));
    }

    public RegistrationIdentity registrationIdentity(String token) {
        TenantInfo previous = null;
        try {
            JwtUser user = jwtService.parse(token);
            if (!"customer_register".equals(user.audience())) throw new BusinessException(ErrorCode.UNAUTHORIZED, "注册凭证无效");
            previous = TenantContext.get();
            TenantContext.set(new TenantInfo(user.tenantId(), user.storeId(), Long.parseLong(user.userId()), "customer", null));
            CustomerEntity customer = customerMapper.selectById(Long.parseLong(user.userId()));
            if (customer == null || customer.status == null || customer.status != 1 || !customer.tenantId.equals(user.tenantId()))
                throw new BusinessException(ErrorCode.UNAUTHORIZED, "注册凭证已过期，请重新登录");
            requireStore(user.storeId());
            return new RegistrationIdentity(user.tenantId(), user.storeId(), customer.id, customer);
        } catch (BusinessException e) { throw e; }
        catch (Exception e) { throw new BusinessException(ErrorCode.UNAUTHORIZED, "注册凭证已过期，请重新登录"); }
        finally { if (previous == null) TenantContext.clear(); else TenantContext.set(previous); }
    }

    @Transactional
    public SessionResult register(String token, String nickname, String avatarUrl, boolean agreedToTerms, String password) {
        if (!agreedToTerms) throw new BusinessException(ErrorCode.BAD_REQUEST, "请先阅读并同意用户协议");
        if (nickname == null || nickname.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "请设置昵称");
        PasswordPolicy.requireValid(password);
        String avatar = avatarUrl == null || avatarUrl.isBlank() ? "/default-avatar.svg" : avatarUrl.trim();
        RegistrationIdentity identity = registrationIdentity(token);
        CustomerEntity customer = identity.customer();
        String nick = nickname.trim();
        StoreEntity store = requireStore(identity.storeId());
        TenantInfo previous = TenantContext.get();
        TenantContext.set(new TenantInfo(identity.tenantId(), identity.storeId(), customer.id, "customer", null));
        try {
            String passwordHash = passwordEncoder.encode(password);
            customerMapper.completeRegistration(customer.id, nick, avatar, passwordHash);
            customer.registrationCompleted = 1;
            customer.passwordHash = passwordHash;
            redis.delete(passwordFailureKey(customer.tenantId, customer.phone));
            playerService.ensureRegisteredPlayer(identity.tenantId(), identity.storeId(), customer.id, customer.phone, nick, avatar);
            customer.nickname = nick; customer.avatarUrl = avatar;
            return issueSession(store, customer);
        } finally {
            if (previous == null) TenantContext.clear(); else TenantContext.set(previous);
        }
    }

    @Transactional
    public Map<String, Object> setPassword(JwtUser principal, String password) {
        if (principal == null || !"customer".equals(principal.audience())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前会话不是顾客会话");
        }
        PasswordPolicy.requireValid(password);
        CustomerEntity customer = customerMapper.selectById(Long.parseLong(principal.userId()));
        if (customer == null || !customer.tenantId.equals(principal.tenantId())
                || customer.status == null || customer.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "顾客账号不存在或已停用");
        }
        customerMapper.updatePassword(customer.id, passwordEncoder.encode(password));
        redis.delete(passwordFailureKey(customer.tenantId, customer.phone));
        return Map.of("passwordSet", true);
    }

    private String passwordFailureKey(Long tenantId, String phone) {
        return "customer:password:fail:" + tenantId + ":" + phone;
    }

    private boolean hasPassword(CustomerEntity customer) {
        return customer != null && customer.passwordHash != null && !customer.passwordHash.isBlank();
    }

    private SessionResult issueSession(StoreEntity store, CustomerEntity customer) {
        String access = jwtService.issue(customer.id.toString(), store.tenantId, store.id, "customer", Set.of("customer:self"), null, 1800);
        String refresh = refreshTokenService.issue(customer.id.toString(), store.tenantId, store.id, "customer", Duration.ofDays(30));
        return new SessionResult(access, 1800, refresh, new CustomerVO(customer.id, customer.phone, customer.nickname, customer.avatarUrl, hasPassword(customer)));
    }

    private void bindPlayerWithContext(StoreEntity store, CustomerEntity customer) {
        TenantInfo previous = TenantContext.get();
        TenantContext.set(new TenantInfo(store.tenantId, store.id, customer.id, "customer", null));
        try { playerService.ensureCustomerPlayer(store.tenantId, store.id, customer.id, customer.phone, customer.nickname, customer.avatarUrl); }
        finally { if (previous == null) TenantContext.clear(); else TenantContext.set(previous); }
    }

    public List<StoreVO> stores(JwtUser principal, Long sourceStoreId) {
        Long tenantId;
        if (principal != null && "customer".equals(principal.audience())) {
            tenantId = principal.tenantId();
        } else if (sourceStoreId != null) {
            tenantId = requireStore(sourceStoreId).tenantId;
        } else if (!publicEntryStoreIds.isEmpty()) {
            return toStoreOptions(publicEntryStoreIds.stream().distinct()
                    .map(storeMapper::findByIdIgnoreTenant)
                    .filter(java.util.Objects::nonNull)
                    .toList());
        } else {
            TenantEntity tenant = tenantMapper.findByCode("starriver");
            if (tenant == null) tenant = tenantMapper.findByCode("somtop");
            if (tenant == null || tenant.status == null || tenant.status != 1) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "暂无可用门店");
            }
            tenantId = tenant.id;
        }
        return toStoreOptions(storeMapper.listByTenant(tenantId));
    }

    private List<StoreVO> toStoreOptions(List<StoreEntity> stores) {
        return stores.stream()
                .filter(s -> s.status != null && s.status != 0)
                .map(s -> new StoreVO(s.id, s.name, s.address, s.status)).toList();
    }

    public SessionResult switchStore(JwtUser principal, Long storeId) {
        if (principal == null || !"customer".equals(principal.audience())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前会话不能切换顾客门店");
        }
        CustomerEntity customer = customerMapper.selectById(Long.parseLong(principal.userId()));
        if (customer == null || customer.status == null || customer.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        StoreEntity store = requireStore(storeId);
        if (!store.tenantId.equals(customer.tenantId) || !store.tenantId.equals(principal.tenantId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "不能切换到其他租户门店");
        }
        bindPlayerWithContext(store, customer);
        playerService.touchCustomerStoreLogin(store.tenantId, store.id, customer.id);
        String access = jwtService.issue(customer.id.toString(), store.tenantId, store.id,
                "customer", Set.of("customer:self"), null, 1800);
        String refresh = refreshTokenService.issue(customer.id.toString(), store.tenantId, store.id,
                "customer", Duration.ofDays(30));
        return new SessionResult(access, 1800, refresh, new CustomerVO(customer.id, customer.phone, customer.nickname, customer.avatarUrl, hasPassword(customer)));
    }

    public SessionResult refresh(String token) {
        RefreshTokenService.Session session = refreshTokenService.consume(token);
        if (session == null || !"customer".equals(session.audience())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "顾客刷新令牌无效或已过期");
        }
        TenantInfo previous = TenantContext.get();
        try {
            Long customerId = Long.parseLong(session.subject());
            TenantContext.set(new TenantInfo(session.tenantId(), session.storeId(), customerId, "customer", null));
            CustomerEntity customer = customerMapper.selectById(customerId);
            if (customer == null || customer.status == null || customer.status != 1
                    || !customer.tenantId.equals(session.tenantId())) {
                throw new BusinessException(ErrorCode.UNAUTHORIZED, "顾客账号不存在或已停用");
            }
            StoreEntity store = requireStore(session.storeId());
            if (!store.tenantId.equals(customer.tenantId)) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "门店不属于当前顾客租户");
            }
            bindPlayerWithContext(store, customer);
            String access = jwtService.issue(customer.id.toString(), store.tenantId, store.id,
                    "customer", Set.of("customer:self"), null, 1800);
            String nextRefresh = refreshTokenService.issue(customer.id.toString(), store.tenantId, store.id,
                    "customer", Duration.ofDays(30));
            return new SessionResult(access, 1800, nextRefresh,
                    new CustomerVO(customer.id, customer.phone, customer.nickname, customer.avatarUrl, hasPassword(customer)));
        } finally {
            if (previous == null) TenantContext.clear(); else TenantContext.set(previous);
        }
    }

    public Map<String, Object> me(JwtUser principal) {
        if (principal == null || !"customer".equals(principal.audience())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前会话不是顾客会话");
        }
        CustomerEntity customer = customerMapper.selectById(Long.parseLong(principal.userId()));
        if (customer == null || !customer.tenantId.equals(principal.tenantId()) || customer.status == null || customer.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        playerService.ensureCustomerPlayer(principal.tenantId(), principal.storeId(), customer.id, customer.phone, customer.nickname, customer.avatarUrl);
        return Map.of("id", customer.id, "phone", customer.phone, "nickname", customer.nickname,
                "avatarUrl", customer.avatarUrl == null ? "" : customer.avatarUrl,
                "phoneVerificationRequired", Integer.valueOf(1).equals(customer.passwordOnly),
                "passwordSet", hasPassword(customer),
                "audience", "customer", "tenantId", customer.tenantId, "storeId", principal.storeId());
    }

    private CustomerEntity pendingCustomer(JwtUser user) {
        if (user == null || !"customer".equals(user.audience()))
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录");
        CustomerEntity c = customerMapper.selectById(Long.parseLong(user.userId()));
        if (c == null || !user.tenantId().equals(c.tenantId) || !Integer.valueOf(1).equals(c.status)
                || !Integer.valueOf(1).equals(c.passwordOnly))
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前账号无需验证或不可用");
        return c;
    }

    public String sendConfirmation(JwtUser user, Long storeId, String phone) {
        CustomerEntity c = pendingCustomer(user);
        if (!user.storeId().equals(storeId) || !c.phone.equals(phone))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "门店或手机号已变化，请刷新");
        return smsCodeService.sendConfirmation(c.tenantId, c.id, c.phone);
    }

    public void confirmPhone(JwtUser user, String password, String code) {
        CustomerEntity c = pendingCustomer(user);
        if (!smsCodeService.verifyConfirmation(c.tenantId, c.id, c.phone, code))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "短信验证码错误或已过期");
        if (!passwordEncoder.matches(password, c.passwordHash))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "登录密码错误，请重新获取验证码");
        if (customerMapper.confirmPhone(c) != 1)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "账号已变化，请刷新后重试");
    }

    private StoreEntity requireStore(Long storeId) {
        StoreEntity store = storeMapper.findByIdIgnoreTenant(storeId);
        if (store == null || store.status == null || store.status == 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在或已停业");
        }
        return store;
    }
}
