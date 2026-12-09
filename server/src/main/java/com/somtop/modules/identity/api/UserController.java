package com.somtop.modules.identity.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.identity.api.dto.AuthDtos.*;
import com.somtop.modules.identity.application.UserService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserService userService;
    public UserController(UserService userService) { this.userService = userService; }

    @GetMapping
    @PreAuthorize("@perm.has('user:view')")
    public ApiResult<List<UserVO>> list() { return ApiResult.ok(userService.list()); }

    @PostMapping
    @PreAuthorize("@perm.has('user:create')")
    public ApiResult<UserVO> create(@Valid @RequestBody CreateUserRequest request) {
        return ApiResult.ok(userService.create(request.username(), request.password(), request.nickname(),
                request.phone(), request.roleId()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("@perm.has('user:update')")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody UpdateUserRequest request) {
        userService.update(id, request.nickname(), request.phone(), request.roleId());
        return ApiResult.ok(null);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("@perm.has('user:status')")
    public ApiResult<Void> status(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        userService.updateStatus(id, body.getOrDefault("status", 1));
        return ApiResult.ok(null);
    }

    @DeleteMapping("/{id}/membership")
    @PreAuthorize("@perm.has('user:update')")
    public ApiResult<Void> removeMembership(@PathVariable Long id) { userService.removeFromStore(id); return ApiResult.ok(null); }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("@perm.has('user:reset-password')")
    public ApiResult<Void> resetPassword(@PathVariable Long id, @RequestBody Map<String, String> body) {
        userService.resetPassword(id, body.get("password"));
        return ApiResult.ok(null);
    }
}
