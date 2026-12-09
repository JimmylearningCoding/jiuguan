package com.somtop.modules.item.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.item.api.dto.CatalogDtos.*;
import com.somtop.modules.item.application.CatalogService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalog")
public class CatalogController {
    private final CatalogService catalogService;
    public CatalogController(CatalogService catalogService) { this.catalogService = catalogService; }

    @GetMapping
    @PreAuthorize("@perm.has('catalog:view')")
    public ApiResult<CatalogVO> list() { return ApiResult.ok(catalogService.list(false)); }

    @GetMapping("/public")
    public ApiResult<CatalogVO> publicList() { return ApiResult.ok(catalogService.list(true)); }

    @PostMapping("/categories")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<CategoryVO> createCategory(@Valid @RequestBody CategoryRequest request) {
        return ApiResult.ok(catalogService.createCategory(request));
    }

    @PatchMapping("/categories/{id}")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<Void> updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        catalogService.updateCategory(id, request);
        return ApiResult.ok(null);
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<Void> deleteCategory(@PathVariable Long id) {
        catalogService.deleteCategory(id);
        return ApiResult.ok(null);
    }

    @PostMapping("/items")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<ItemVO> createItem(@Valid @RequestBody ItemRequest request) {
        return ApiResult.ok(catalogService.createItem(request));
    }

    @PatchMapping("/items/{id}")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<ItemVO> updateItem(@PathVariable Long id, @Valid @RequestBody ItemRequest request) {
        return ApiResult.ok(catalogService.updateItem(id, request));
    }

    @PatchMapping("/items/{id}/sort")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<Void> reorderItem(@PathVariable Long id, @RequestBody java.util.Map<String, Integer> body) {
        catalogService.reorderItem(id, body.get("sort"));
        return ApiResult.ok(null);
    }

    @DeleteMapping("/items/{id}")
    @PreAuthorize("@perm.has('catalog:update')")
    public ApiResult<Void> disableItem(@PathVariable Long id) {
        catalogService.disableItem(id);
        return ApiResult.ok(null);
    }
}
