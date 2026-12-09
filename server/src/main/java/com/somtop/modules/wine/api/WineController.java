package com.somtop.modules.wine.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.wine.application.WineService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/wine")
public class WineController {
    private final WineService service;
    public WineController(WineService service) { this.service = service; }

    @GetMapping("/home")
    @PreAuthorize("@perm.has('catalog:view')")
    public ApiResult<Map<String, Object>> home() { return ApiResult.ok(service.home()); }

    @PutMapping("/home")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<Map<String, Object>> saveHome(@RequestBody Map<String, Object> body) { return ApiResult.ok(service.saveHome(body)); }
}
