package com.somtop.modules.tenant.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.api.dto.AuthDtos.StoreVO;
import com.somtop.modules.identity.domain.MembershipEntity;
import com.somtop.modules.identity.domain.RoleEntity;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.identity.infrastructure.RoleMapper;
import com.somtop.modules.tenant.domain.StoreEntity;
import com.somtop.modules.tenant.infrastructure.StoreMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class StoreService {
    private final StoreMapper storeMapper;
    private final RoleMapper roleMapper;
    private final MembershipMapper membershipMapper;
    private final AuditService auditService;

    public StoreService(StoreMapper storeMapper, RoleMapper roleMapper, MembershipMapper membershipMapper, AuditService auditService) {
        this.storeMapper = storeMapper;
        this.roleMapper = roleMapper;
        this.membershipMapper = membershipMapper;
        this.auditService = auditService;
    }

    public List<StoreVO> listForCurrentUser() {
        Long tenantId = TenantContext.tenantId();
        Long userId = TenantContext.userId();
        List<StoreEntity> stores = TenantContext.actorId() != null
                ? storeMapper.listByTenant(tenantId)
                : storeMapper.listForUser(tenantId, userId);
        return stores.stream().map(s -> new StoreVO(s.id, s.name, s.address, s.status)).toList();
    }

    public List<StoreVO> listAllForPlatform(Long tenantId) {
        return storeMapper.listByTenant(tenantId).stream()
                .map(s -> new StoreVO(s.id, s.name, s.address, s.status)).toList();
    }

    @Transactional
    public StoreVO create(String name, String address, String logoUrl, String bannerUrl) {
        Long tenantId = TenantContext.tenantId();
        Long userId = TenantContext.userId();
        if (storeMapper.countByName(tenantId, name) > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "门店名称已存在");
        }
        List<StoreEntity> existing = storeMapper.listByTenant(tenantId);
        if (existing.isEmpty()) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "租户下没有可复制的角色模板");
        StoreEntity templateStore = existing.get(0);

        StoreEntity store = new StoreEntity();
        store.tenantId = tenantId;
        store.name = name;
        store.address = address;
        store.logoUrl = logoUrl;
        store.bannerUrl = bannerUrl;
        store.status = 2;
        storeMapper.insert(store);

        RoleEntity ownerRole = null;
        for (RoleEntity template : roleMapper.listByStore(tenantId, templateStore.id)) {
            RoleEntity role = new RoleEntity();
            role.tenantId = tenantId;
            role.storeId = store.id;
            role.roleKey = template.roleKey;
            role.roleName = template.roleName;
            role.terminal = template.terminal;
            role.isBuiltin = template.isBuiltin;
            role.status = 1;
            roleMapper.insert(role);
            roleMapper.copyPermissions(template.id, role.id, store.id);
            if ("OWNER".equals(role.roleKey)) ownerRole = role;
        }
        if (ownerRole == null) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "缺少 OWNER 角色模板");

        MembershipEntity membership = new MembershipEntity();
        membership.tenantId = tenantId;
        membership.storeId = store.id;
        membership.userId = userId;
        membership.roleId = ownerRole.id;
        membership.displayName = "老板";
        membership.status = 1;
        membershipMapper.insert(membership);

        auditService.record("STORE_CREATE", "STORE", store.id, 1, Map.of("name", name));
        return new StoreVO(store.id, store.name, store.address, store.status);
    }

    @Transactional
    public void update(Long storeId, String name, String address, String logoUrl, String bannerUrl) {
        StoreEntity store = requireStore(storeId);
        if (name != null && !name.isBlank() && !name.equals(store.name)) {
            if (storeMapper.countByName(store.tenantId, name) > 0) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "门店名称已存在");
            }
            store.name = name;
        }
        if (address != null) store.address = address;
        if (logoUrl != null) store.logoUrl = logoUrl;
        if (bannerUrl != null) store.bannerUrl = bannerUrl;
        storeMapper.updateById(store);
        auditService.record("STORE_UPDATE", "STORE", storeId, 1, Map.of("name", store.name));
    }

    public void updateStatus(Long storeId, int status) {
        if (status < 0 || status > 2) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法状态");
        StoreEntity store = requireStore(storeId);
        store.status = status;
        storeMapper.updateById(store);
        auditService.record("STORE_STATUS", "STORE", storeId, 1, Map.of("status", status));
    }

    private StoreEntity requireStore(Long storeId) {
        StoreEntity store = storeMapper.findByIdIgnoreTenant(storeId);
        if (store == null || !store.tenantId.equals(TenantContext.tenantId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在");
        }
        return store;
    }
}
