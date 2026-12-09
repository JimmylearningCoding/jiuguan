package com.somtop.modules.identity.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.identity.api.dto.AuthDtos.RoleVO;
import com.somtop.modules.identity.api.dto.AuthDtos.RoleRequest;
import com.somtop.modules.identity.application.RoleService;
import com.somtop.modules.identity.domain.PermissionEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class RoleController {
    private final RoleService roleService;
    public RoleController(RoleService roleService) { this.roleService = roleService; }

    public record ReplacePermissionsRequest(List<String> permissionKeys) {}

    @GetMapping("/roles")
    @PreAuthorize("@perm.has('role:view')")
    public ApiResult<List<RoleVO>> roles() { return ApiResult.ok(roleService.list()); }

    @GetMapping("/permissions")
    @PreAuthorize("@perm.has('role:view')")
    public ApiResult<List<PermissionEntity>> permissions() { return ApiResult.ok(roleService.permissions()); }

    @PostMapping("/roles")
    @PreAuthorize("@perm.has('role:update')")
    public ApiResult<RoleVO> create(@RequestBody RoleRequest request) {
        return ApiResult.ok(roleService.create(request.roleName(), request.terminal(), request.status(), request.permissions()));
    }

    @PatchMapping("/roles/{id}")
    @PreAuthorize("@perm.has('role:update')")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody RoleRequest request) {
        roleService.update(id, request.roleName(), request.status(), request.permissions());
        return ApiResult.ok(null);
    }

    @PatchMapping("/roles/{id}/status")
    @PreAuthorize("@perm.has('role:update')")
    public ApiResult<Void> status(@PathVariable Long id, @RequestBody java.util.Map<String,Integer> body) {
        roleService.updateStatus(id, body.get("status"));
        return ApiResult.ok(null);
    }

    @DeleteMapping("/roles/{id}")
    @PreAuthorize("@perm.has('role:update')")
    public ApiResult<Void> delete(@PathVariable Long id) { roleService.delete(id); return ApiResult.ok(null); }

    @PutMapping("/roles/{id}/permissions")
    @PreAuthorize("@perm.has('role:update')")
    public ApiResult<Void> replace(@PathVariable Long id, @RequestBody ReplacePermissionsRequest request) {
        roleService.replacePermissions(id, request.permissionKeys());
        return ApiResult.ok(null);
    }
}
