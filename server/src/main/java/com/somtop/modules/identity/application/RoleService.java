package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.api.dto.AuthDtos.RoleVO;
import com.somtop.modules.identity.domain.PermissionEntity;
import com.somtop.modules.identity.domain.RoleEntity;
import com.somtop.modules.identity.infrastructure.PermissionMapper;
import com.somtop.modules.identity.infrastructure.RoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RoleService {
    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final AuditService auditService;

    public RoleService(RoleMapper roleMapper, PermissionMapper permissionMapper, AuditService auditService) {
        this.roleMapper = roleMapper;
        this.permissionMapper = permissionMapper;
        this.auditService = auditService;
    }

    public List<RoleVO> list() {
        return roleMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .map(r -> new RoleVO(r.id, r.roleKey, r.roleName, r.terminal, roleMapper.listPermissions(r.id)))
                .toList();
    }

    public List<PermissionEntity> permissions() { return permissionMapper.listAll(); }

    @Transactional
    public void replacePermissions(Long roleId, List<String> permissionKeys) {
        if (permissionKeys == null) permissionKeys = List.of();
        RoleEntity role = roleMapper.findByIdIgnoreTenant(roleId);
        if (role == null || !role.tenantId.equals(TenantContext.tenantId())
                || !role.storeId.equals(TenantContext.storeId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "角色不存在");
        }
        if ("OWNER".equals(role.roleKey)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "OWNER 角色权限不可修改");
        }
        Set<String> valid = permissionMapper.listAll().stream().map(p -> p.permissionKey).collect(Collectors.toSet());
        for (String key : permissionKeys) {
            if (!valid.contains(key)) throw new BusinessException(ErrorCode.BAD_REQUEST, "未知权限：" + key);
        }
        roleMapper.clearPermissions(roleId);
        for (String key : permissionKeys) {
            roleMapper.addPermission(role.tenantId, role.storeId, roleId, key);
        }
        auditService.record("ROLE_PERMISSION_UPDATE", "ROLE", roleId, 2, Map.of("permissions", permissionKeys));
    }
}
