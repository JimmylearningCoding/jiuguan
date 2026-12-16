package com.somtop.modules.notice.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.notice.application.NoticeService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notices")
public class NoticeController {
    private final NoticeService service;
    public NoticeController(NoticeService service) { this.service = service; }

    @GetMapping @PreAuthorize("@perm.has('store:view')")
    public ApiResult<List<Map<String, Object>>> list() { return ApiResult.ok(service.list()); }

    @PostMapping @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Map<String, Object>> create(@RequestBody Map<String, Object> body) { return ApiResult.ok(service.create(body)); }

    @PutMapping("/{id}") @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody Map<String, Object> body) { service.update(id, body); return ApiResult.ok(null); }

    @DeleteMapping("/{id}") @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Void> delete(@PathVariable Long id) { service.delete(id); return ApiResult.ok(null); }

    @PatchMapping("/{id}/move") @PreAuthorize("@perm.has('store:update')")
    public ApiResult<Void> move(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        service.move(id, body == null ? null : String.valueOf(body.get("direction")));
        return ApiResult.ok(null);
    }
}
