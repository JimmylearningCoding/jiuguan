package com.somtop.modules.battle.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.battle.api.dto.BattleDtos.*;
import com.somtop.modules.battle.application.BattleTemplateService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class BattleTemplateController {
    private final BattleTemplateService service;
    public BattleTemplateController(BattleTemplateService service) { this.service = service; }

    @GetMapping("/battle-templates")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<TemplateVO>> templates() { return ApiResult.ok(service.templates()); }

    @PostMapping("/battle-templates")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<TemplateVO> createTemplate(@Valid @RequestBody TemplateRequest request) { return ApiResult.ok(service.create(request)); }

    @PatchMapping("/battle-templates/{id}")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<TemplateVO> updateTemplate(@PathVariable Long id, @Valid @RequestBody TemplateRequest request) {
        return ApiResult.ok(service.update(id, request));
    }

    @PatchMapping("/battle-templates/{id}/status")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<TemplateVO> updateStatus(@PathVariable Long id, @RequestBody TemplateStatusRequest request) {
        return ApiResult.ok(service.updateStatus(id, request));
    }

    @PostMapping("/battle-templates/initialize-defaults")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<List<TemplateVO>> initializeDefaults() {
        return ApiResult.ok(service.initializeDefaults());
    }

    @GetMapping("/rooms")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<RoomVO>> rooms() { return ApiResult.ok(service.rooms()); }

    @PostMapping("/rooms")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<RoomVO> createRoom(@Valid @RequestBody RoomRequest request) { return ApiResult.ok(service.createRoom(request)); }

    @DeleteMapping("/rooms/{id}")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<Void> deleteRoom(@PathVariable Long id) { service.deleteRoom(id); return ApiResult.ok(null); }

    @PutMapping("/booths/{id}")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BoothVO> updateBooth(@PathVariable Long id, @Valid @RequestBody BoothRequest request) {
        return ApiResult.ok(service.updateBooth(id, request));
    }

    @DeleteMapping("/booths/{id}")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<Void> deleteBooth(@PathVariable Long id) { service.deleteBooth(id); return ApiResult.ok(null); }

    @GetMapping("/booths")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<BoothVO>> booths() { return ApiResult.ok(service.booths()); }

    @PostMapping("/booths")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<BoothVO> createBooth(@Valid @RequestBody BoothRequest request) { return ApiResult.ok(service.createBooth(request)); }
}
