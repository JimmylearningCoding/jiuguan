package com.somtop.modules.identity.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.identity.api.dto.AuthDtos.RoleVO;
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

    @PutMapping("/roles/{id}/permissions")
    @PreAuthorize("@perm.has('role:update')")
    public ApiResult<Void> replace(@PathVariable Long id, @RequestBody ReplacePermissionsRequest request) {
        roleService.replacePermissions(id, request.permissionKeys());
        return ApiResult.ok(null);
    }
}
