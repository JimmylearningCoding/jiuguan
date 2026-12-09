package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.common.security.JwtService;
import com.somtop.common.security.JwtUser;
import com.somtop.common.security.RefreshTokenService;
import com.somtop.modules.identity.api.dto.AuthDtos.CustomerVO;
import com.somtop.modules.identity.domain.CustomerEntity;
import com.somtop.modules.identity.infrastructure.CustomerMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

@Service
public class CustomerAuthService {
    public record SessionResult(String accessToken, long expiresIn, String refreshToken, CustomerVO customer) {}

    private final StoreMapper storeMapper;
    private final CustomerMapper customerMapper;
    private final SmsCodeService smsCodeService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public CustomerAuthService(StoreMapper storeMapper, CustomerMapper customerMapper, SmsCodeService smsCodeService,
                               JwtService jwtService, RefreshTokenService refreshTokenService) {
        this.storeMapper = storeMapper;
        this.customerMapper = customerMapper;
        this.smsCodeService = smsCodeService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    public String sendCode(Long storeId, String phone) {
        StoreEntity store = requireStore(storeId);
        return smsCodeService.send(store.tenantId, phone);
    }

    public SessionResult login(Long storeId, String phone, String code) {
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
            customerMapper.insertCustomer(customer);
        }
        if (customer.status == null || customer.status != 1) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已停用");
        }
        customerMapper.touchLogin(customer.id);
        String access = jwtService.issue(customer.id.toString(), store.tenantId, store.id, "customer", Set.of("customer:self"), null, 1800);
        String refresh = refreshTokenService.issue(customer.id.toString(), store.tenantId, store.id, "customer", Duration.ofDays(30));
        return new SessionResult(access, 1800, refresh, new CustomerVO(customer.id, customer.phone, customer.nickname));
    }

    public Map<String, Object> me(JwtUser principal) {
        CustomerEntity customer = customerMapper.selectById(Long.parseLong(principal.userId()));
        if (customer == null || customer.status == null || customer.status != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        return Map.of("id", customer.id, "phone", customer.phone, "nickname", customer.nickname,
                "audience", "customer", "tenantId", customer.tenantId, "storeId", principal.storeId());
    }

    private StoreEntity requireStore(Long storeId) {
        StoreEntity store = storeMapper.findByIdIgnoreTenant(storeId);
        if (store == null || store.status == null || store.status == 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在或已停业");
        }
        return store;
    }
}
