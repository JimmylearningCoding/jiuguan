package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.api.dto.AuthDtos.RoleVO;
import com.somtop.modules.identity.domain.PermissionEntity;
import com.somtop.modules.identity.domain.RoleEntity;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.identity.infrastructure.PermissionMapper;
import com.somtop.modules.identity.infrastructure.RoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RoleService {
    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final MembershipMapper membershipMapper;
    private final AuditService auditService;

    public RoleService(RoleMapper roleMapper, PermissionMapper permissionMapper, MembershipMapper membershipMapper, AuditService auditService) {
        this.roleMapper = roleMapper;
        this.permissionMapper = permissionMapper;
        this.membershipMapper = membershipMapper;
        this.auditService = auditService;
    }

    public List<RoleVO> list() {
        return roleMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .filter(r -> !"SUPER_ADMIN".equals(r.roleKey))
                .map(r -> new RoleVO(r.id, r.roleKey, r.roleName, r.terminal, roleMapper.listPermissions(r.id), r.status, r.isBuiltin))
                .toList();
    }

    public List<PermissionEntity> permissions() { return permissionMapper.listAll(); }

    @Transactional
    public RoleVO create(String roleName, String terminal, Integer status, List<String> permissionKeys) {
        if (roleName == null || roleName.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "角色名称不能为空");
        String term = terminal == null ? "ADMIN" : terminal.toUpperCase();
        if (!List.of("ADMIN", "ADMIN_WEB", "DEALER", "DEALER_APP").contains(term)) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法终端类型");
        String storedTerm = term.startsWith("DEALER") ? "DEALER" : "ADMIN";
        RoleEntity role = new RoleEntity();
        role.tenantId = TenantContext.tenantId(); role.storeId = TenantContext.storeId();
        role.roleKey = "CUSTOM_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        role.roleName = roleName.trim(); role.terminal = storedTerm;
        role.isBuiltin = 0; role.status = status == null ? 1 : (status == 0 ? 0 : 1);
        roleMapper.insert(role);
        replacePermissions(role.id, permissionKeys == null ? List.of() : permissionKeys);
        auditService.record("ROLE_CREATE", "ROLE", role.id, 1, Map.of("roleName", role.roleName));
        return new RoleVO(role.id, role.roleKey, role.roleName, role.terminal, roleMapper.listPermissions(role.id), role.status, role.isBuiltin);
    }

    @Transactional
    public void update(Long roleId, String roleName, Integer status, List<String> permissionKeys) {
        RoleEntity role = requireRole(roleId);
        if ("OWNER".equals(role.roleKey) || "SUPER_ADMIN".equals(role.roleKey)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "受保护角色不可修改");
        if (roleName != null && !roleName.isBlank()) { role.roleName = roleName.trim(); roleMapper.updateById(role); }
        if (status != null) roleMapper.updateStatus(roleId, role.tenantId, role.storeId, status == 0 ? 0 : 1);
        if (permissionKeys != null) replacePermissions(roleId, permissionKeys);
        auditService.record("ROLE_UPDATE", "ROLE", roleId, 1, Map.of("roleName", String.valueOf(role.roleName)));
    }

    @Transactional
    public void updateStatus(Long roleId, Integer status) {
        RoleEntity role = requireRole(roleId);
        if ("OWNER".equals(role.roleKey) || "SUPER_ADMIN".equals(role.roleKey)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "受保护角色不可停用");
        roleMapper.updateStatus(roleId, role.tenantId, role.storeId, status == null || status == 0 ? 0 : 1);
        auditService.record("ROLE_STATUS", "ROLE", roleId, 2, Map.of("status", status == null ? 0 : status));
    }

    @Transactional
    public void delete(Long roleId) {
        RoleEntity role = requireRole(roleId);
        if (role.isBuiltin != null && role.isBuiltin == 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "内置角色不可删除");
        if ("OWNER".equals(role.roleKey) || "SUPER_ADMIN".equals(role.roleKey)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "受保护角色不可删除");
        if (membershipMapper.countByRole(TenantContext.tenantId(), TenantContext.storeId(), roleId) > 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该角色下还有用户，不能删除");
        roleMapper.clearPermissions(roleId);
        roleMapper.softDelete(roleId, role.tenantId, role.storeId);
        auditService.record("ROLE_DELETE", "ROLE", roleId, 2, Map.of("roleName", role.roleName));
    }

    private RoleEntity requireRole(Long roleId) {
        RoleEntity role = roleMapper.findByIdIgnoreTenant(roleId);
        if (role == null || !role.tenantId.equals(TenantContext.tenantId()) || !role.storeId.equals(TenantContext.storeId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "角色不存在");
        }
        return role;
    }

    @Transactional
    public void replacePermissions(Long roleId, List<String> permissionKeys) {
        if (permissionKeys == null) permissionKeys = List.of();
        RoleEntity role = roleMapper.findByIdIgnoreTenant(roleId);
        if (role == null || !role.tenantId.equals(TenantContext.tenantId())
                || !role.storeId.equals(TenantContext.storeId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "角色不存在");
        }
        if ("OWNER".equals(role.roleKey) || "SUPER_ADMIN".equals(role.roleKey)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "受保护角色的权限不可修改");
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
