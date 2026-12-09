package com.somtop.modules.item.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record CategoryRequest(@NotBlank String name, String iconUrl, Integer sort, Integer status) {}
    public record SkuInput(String skuCode, String specsJson, Long cashPriceCent, Long unitsPrice) {}
    public record ComponentInput(@NotNull Long compItemId, @NotBlank String compType,
                                 Integer quantity, Integer expireDays) {}
    public record ItemRequest(@NotBlank String itemType, @NotBlank String name, String unit,
                              String description, String iconUrl, Integer sellStatus, Integer isCore,
                              List<SkuInput> skus, List<ComponentInput> components) {}
    public record CategoryVO(Long id, String name, String iconUrl, Integer sort, Integer status) {}
    public record SkuVO(Long id, String skuCode, String specsJson, Long cashPriceCent, Long unitsPrice) {}
    public record ComponentVO(Long id, Long compItemId, String compType, Integer quantity, Integer expireDays) {}
    public record ItemVO(Long id, String itemType, String name, String unit, String description,
                         String iconUrl, Integer sellStatus, Integer isCore,
                         List<SkuVO> skus, List<ComponentVO> components) {}
    public record CatalogVO(List<CategoryVO> categories, List<ItemVO> items) {}
}
