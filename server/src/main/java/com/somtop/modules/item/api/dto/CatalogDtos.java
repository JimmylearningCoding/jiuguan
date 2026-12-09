package com.somtop.modules.item.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record CategoryRequest(@NotBlank String name, String iconUrl, Integer sort, Integer status) {}
    public record SkuInput(String skuCode, String specsJson, Long cashPriceCent, Long unitsPrice, Long drinkCardItemId) {}
    public record ComponentInput(@NotNull Long compItemId, @NotBlank String compType,
                                 Integer quantity, Integer expireDays) {}
    public record OptionGroupInput(String name, Integer selectionType, List<String> values, Integer sort) {}
    public record ItemRequest(@NotBlank String itemType, Long categoryId, @NotBlank String name, String unit,
                              String description, String iconUrl, Integer sellStatus, Integer isCore, Integer sort,
                              List<SkuInput> skus, List<ComponentInput> components, List<OptionGroupInput> optionGroups) {}
    public record CategoryVO(Long id, String name, String iconUrl, Integer sort, Integer status) {}
    public record SkuVO(Long id, String skuCode, String specsJson, Long cashPriceCent, Long unitsPrice, Long drinkCardItemId) {}
    public record ComponentVO(Long id, Long compItemId, String compType, Integer quantity, Integer expireDays) {}
    public record OptionGroupVO(Long id, String name, Integer selectionType, List<String> values, Integer sort) {}
    public record ItemVO(Long id, String itemType, Long categoryId, String name, String unit, String description,
                         String iconUrl, Integer sellStatus, Integer isCore, Integer sort,
                         List<SkuVO> skus, List<ComponentVO> components, List<OptionGroupVO> optionGroups) {}
    public record CatalogVO(List<CategoryVO> categories, List<ItemVO> items) {}
}
