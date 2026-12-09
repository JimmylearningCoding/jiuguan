package com.somtop.modules.item.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.api.dto.CatalogDtos.*;
import com.somtop.modules.item.domain.*;
import com.somtop.modules.item.infrastructure.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class CatalogService {
    private final CategoryMapper categoryMapper;
    private final ItemMapper itemMapper;
    private final SkuMapper skuMapper;
    private final ComponentMapper componentMapper;
    private final AuditService auditService;

    public CatalogService(CategoryMapper categoryMapper, ItemMapper itemMapper, SkuMapper skuMapper,
                          ComponentMapper componentMapper, AuditService auditService) {
        this.categoryMapper = categoryMapper;
        this.itemMapper = itemMapper;
        this.skuMapper = skuMapper;
        this.componentMapper = componentMapper;
        this.auditService = auditService;
    }

    public CatalogVO list(boolean sellingOnly) {
        Long tenantId = TenantContext.tenantId();
        Long storeId = TenantContext.storeId();
        List<CategoryVO> categories = categoryMapper.listByStore(tenantId, storeId).stream()
                .map(c -> new CategoryVO(c.id, c.name, c.iconUrl, c.sort, c.status)).toList();
        List<ItemEntity> items = sellingOnly ? itemMapper.listSelling(tenantId, storeId) : itemMapper.listAll(tenantId, storeId);
        List<ItemVO> itemVOs = items.stream().map(this::toVO).toList();
        return new CatalogVO(categories, itemVOs);
    }

    @Transactional
    public CategoryVO createCategory(CategoryRequest req) {
        CategoryEntity c = new CategoryEntity();
        c.tenantId = TenantContext.tenantId(); c.storeId = TenantContext.storeId();
        c.name = req.name(); c.iconUrl = req.iconUrl();
        c.sort = req.sort() == null ? 0 : req.sort();
        c.status = req.status() == null ? 1 : req.status();
        categoryMapper.insert(c);
        auditService.record("CATALOG_CATEGORY_CREATE", "CATEGORY", c.id, 1, Map.of("name", c.name));
        return new CategoryVO(c.id, c.name, c.iconUrl, c.sort, c.status);
    }

    @Transactional
    public void updateCategory(Long id, CategoryRequest req) {
        CategoryEntity c = categoryMapper.selectById(id);
        if (c == null || !c.tenantId.equals(TenantContext.tenantId()) || !c.storeId.equals(TenantContext.storeId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "品类不存在");
        }
        c.name = req.name(); c.iconUrl = req.iconUrl();
        if (req.sort() != null) c.sort = req.sort();
        if (req.status() != null) c.status = req.status();
        categoryMapper.updateById(c);
        auditService.record("CATALOG_CATEGORY_UPDATE", "CATEGORY", id, 1, Map.of("name", c.name));
    }

    @Transactional
    public void deleteCategory(Long id) {
        CategoryEntity c = categoryMapper.selectById(id);
        if (c == null || !c.tenantId.equals(TenantContext.tenantId()) || !c.storeId.equals(TenantContext.storeId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "品类不存在");
        }
        categoryMapper.deleteById(id);
        auditService.record("CATALOG_CATEGORY_DELETE", "CATEGORY", id, 1, Map.of());
    }

    @Transactional
    public ItemVO createItem(ItemRequest req) {
        validateType(req.itemType());
        ItemEntity item = new ItemEntity();
        item.tenantId = TenantContext.tenantId(); item.storeId = TenantContext.storeId();
        item.itemType = req.itemType(); item.name = req.name(); item.unit = req.unit();
        item.description = req.description(); item.iconUrl = req.iconUrl();
        item.sellStatus = req.sellStatus() == null ? 1 : req.sellStatus();
        item.isCore = req.isCore() == null ? 0 : req.isCore();
        itemMapper.insert(item);
        saveSkus(item.id, req.skus());
        saveComponents(item.id, req.components());
        auditService.record("CATALOG_ITEM_CREATE", "ITEM", item.id, 1, Map.of("name", item.name, "type", item.itemType));
        return toVO(item);
    }

    @Transactional
    public ItemVO updateItem(Long id, ItemRequest req) {
        ItemEntity item = itemMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "商品不存在");
        validateType(req.itemType());
        item.itemType = req.itemType(); item.name = req.name(); item.unit = req.unit();
        item.description = req.description(); item.iconUrl = req.iconUrl();
        if (req.sellStatus() != null) item.sellStatus = req.sellStatus();
        if (req.isCore() != null) item.isCore = req.isCore();
        itemMapper.updateById(item);
        if (req.skus() != null) { skuMapper.deleteByItem(item.tenantId, item.storeId, item.id); saveSkus(item.id, req.skus()); }
        if (req.components() != null) { componentMapper.deleteByPackage(item.tenantId, item.storeId, item.id); saveComponents(item.id, req.components()); }
        auditService.record("CATALOG_ITEM_UPDATE", "ITEM", item.id, 1, Map.of("name", item.name));
        return toVO(item);
    }

    @Transactional
    public void disableItem(Long id) {
        ItemEntity item = itemMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "商品不存在");
        item.sellStatus = 0;
        itemMapper.updateById(item);
        auditService.record("CATALOG_ITEM_DISABLE", "ITEM", id, 1, Map.of("name", item.name));
    }

    private void saveSkus(Long itemId, List<SkuInput> skus) {
        if (skus == null) return;
        for (SkuInput s : skus) {
            SkuEntity sku = new SkuEntity();
            sku.tenantId = TenantContext.tenantId(); sku.storeId = TenantContext.storeId();
            sku.itemId = itemId; sku.skuCode = s.skuCode(); sku.specsJson = s.specsJson();
            sku.cashPriceCent = s.cashPriceCent(); sku.unitsPrice = s.unitsPrice();
            skuMapper.insert(sku);
        }
    }

    private void saveComponents(Long packageItemId, List<ComponentInput> components) {
        if (components == null) return;
        for (ComponentInput c : components) {
            ComponentEntity e = new ComponentEntity();
            e.tenantId = TenantContext.tenantId(); e.storeId = TenantContext.storeId();
            e.packageItemId = packageItemId; e.compItemId = c.compItemId(); e.compType = c.compType();
            e.quantity = c.quantity() == null ? 1 : c.quantity();
            e.expireDays = c.expireDays();
            componentMapper.insert(e);
        }
    }

    private void validateType(String type) {
        if (!List.of("TICKET", "DRINK_CARD", "PRODUCT", "PACKAGE", "GIFT", "PHYSICAL", "FRAGMENT").contains(type)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "非法商品类型");
        }
    }

    private ItemVO toVO(ItemEntity i) {
        List<SkuVO> skus = skuMapper.listByItem(i.tenantId, i.storeId, i.id).stream()
                .map(s -> new SkuVO(s.id, s.skuCode, s.specsJson, s.cashPriceCent, s.unitsPrice)).toList();
        List<ComponentVO> comps = componentMapper.listByPackage(i.tenantId, i.storeId, i.id).stream()
                .map(c -> new ComponentVO(c.id, c.compItemId, c.compType, c.quantity, c.expireDays)).toList();
        return new ItemVO(i.id, i.itemType, i.name, i.unit, i.description, i.iconUrl, i.sellStatus, i.isCore, skus, comps);
    }
}
