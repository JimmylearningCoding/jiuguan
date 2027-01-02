package com.somtop.modules.item.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.api.dto.CatalogDtos.*;
import com.somtop.modules.item.domain.*;
import com.somtop.modules.item.infrastructure.*;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final JdbcTemplate jdbc;

    public CatalogService(CategoryMapper categoryMapper, ItemMapper itemMapper, SkuMapper skuMapper,
                          ComponentMapper componentMapper, AuditService auditService, JdbcTemplate jdbc) {
        this.categoryMapper = categoryMapper;
        this.itemMapper = itemMapper;
        this.skuMapper = skuMapper;
        this.componentMapper = componentMapper;
        this.auditService = auditService;
        this.jdbc = jdbc;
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
        if (isStoreCard(req.itemType())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请使用本店已有的酒卡或游戏卡");
        }
        validatePackage(req);
        validateDrink(req);
        ItemEntity item = new ItemEntity();
        item.tenantId = TenantContext.tenantId(); item.storeId = TenantContext.storeId();
        item.itemType = req.itemType(); item.categoryId = req.categoryId(); item.name = req.name(); item.unit = req.unit();
        item.description = req.description(); item.iconUrl = req.iconUrl(); item.sort = req.sort() == null ? 0 : req.sort();
        item.sellStatus = req.sellStatus() == null ? 1 : req.sellStatus();
        item.isCore = req.isCore() == null ? 0 : req.isCore();
        itemMapper.insert(item);
        saveSkus(item.id, req.skus());
        saveComponents(item.id, req.components());
        saveOptionGroups(item.id, req.optionGroups());
        auditService.record("CATALOG_ITEM_CREATE", "ITEM", item.id, 1, Map.of("name", item.name, "type", item.itemType));
        return toVO(item);
    }

    @Transactional
    public ItemVO updateItem(Long id, ItemRequest req) {
        ItemEntity item = itemMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "商品不存在");
        validateType(req.itemType());
        if (!item.itemType.equals(req.itemType()) && (isStoreCard(item.itemType) || isStoreCard(req.itemType()))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "酒卡和游戏卡不能与其他商品类型互相转换");
        }
        if ("GAME_CARD".equals(item.itemType) && req.sellStatus() != null && req.sellStatus() != 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "游戏卡是比赛入场凭证，不能停用");
        }
        validatePackage(req);
        validateDrink(req);
        item.itemType = req.itemType(); item.categoryId = req.categoryId(); item.name = req.name(); item.unit = req.unit();
        item.description = req.description(); item.iconUrl = req.iconUrl(); item.sort = req.sort() == null ? 0 : req.sort();
        if (req.sellStatus() != null) item.sellStatus = req.sellStatus();
        if (req.isCore() != null) item.isCore = req.isCore();
        itemMapper.updateById(item);
        if (req.skus() != null) { skuMapper.deleteByItem(item.tenantId, item.storeId, item.id); saveSkus(item.id, req.skus()); }
        if (req.components() != null) { componentMapper.deleteByPackage(item.tenantId, item.storeId, item.id); saveComponents(item.id, req.components()); }
        if (req.optionGroups() != null) { saveOptionGroups(item.id, req.optionGroups(), true); }
        auditService.record("CATALOG_ITEM_UPDATE", "ITEM", item.id, 1, Map.of("name", item.name));
        return toVO(item);
    }

    @Transactional
    public void disableItem(Long id) {
        ItemEntity item = itemMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "商品不存在");
        if ("GAME_CARD".equals(item.itemType)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "游戏卡是比赛入场凭证，不能删除或停用");
        }
        item.sellStatus = 0;
        itemMapper.updateById(item);
        auditService.record("CATALOG_ITEM_DISABLE", "ITEM", id, 1, Map.of("name", item.name));
    }

    @Transactional
    public void reorderItem(Long id, Integer sort) {
        ItemEntity item = itemMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (item == null) throw new BusinessException(ErrorCode.NOT_FOUND, "商品不存在");
        item.sort = sort == null ? 0 : sort;
        itemMapper.updateById(item);
        auditService.record("CATALOG_ITEM_SORT", "ITEM", id, 1, Map.of("sort", item.sort));
    }

    private void saveOptionGroups(Long itemId, List<OptionGroupInput> groups) { saveOptionGroups(itemId, groups, false); }

    private void saveOptionGroups(Long itemId, List<OptionGroupInput> groups, boolean replace) {
        if (groups == null) return;
        if (replace) {
            jdbc.update("DELETE FROM it_option WHERE tenant_id=? AND store_id=? AND group_id IN (SELECT id FROM it_option_group WHERE item_id=? AND tenant_id=? AND store_id=?)", TenantContext.tenantId(), TenantContext.storeId(), itemId, TenantContext.tenantId(), TenantContext.storeId());
            jdbc.update("DELETE FROM it_option_group WHERE tenant_id=? AND store_id=? AND item_id=?", TenantContext.tenantId(), TenantContext.storeId(), itemId);
        }
        int sort = 0;
        for (OptionGroupInput g : groups) {
            if (g.name() == null || g.name().isBlank()) continue;
            jdbc.update("INSERT INTO it_option_group(tenant_id,store_id,item_id,name,selection_type,sort) VALUES(?,?,?,?,?,?)",
                    TenantContext.tenantId(), TenantContext.storeId(), itemId, g.name(), g.selectionType() == null ? 1 : g.selectionType(), g.sort() == null ? sort : g.sort());
            Long gid = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            if (g.values() != null) for (int i = 0; i < g.values().size(); i++) {
                String v = g.values().get(i);
                if (v == null || v.isBlank()) continue;
                jdbc.update("INSERT INTO it_option(tenant_id,store_id,group_id,name,sort) VALUES(?,?,?,?,?)", TenantContext.tenantId(), TenantContext.storeId(), gid, v.trim(), i * 10);
            }
            sort += 10;
        }
    }

    private List<OptionGroupVO> optionGroups(Long itemId) {
        List<Map<String, Object>> groups = jdbc.queryForList("SELECT id,name,selection_type AS selectionType,sort FROM it_option_group WHERE tenant_id=? AND store_id=? AND item_id=? AND deleted_at IS NULL ORDER BY sort,id", TenantContext.tenantId(), TenantContext.storeId(), itemId);
        return groups.stream().map(g -> {
            Long gid = ((Number) g.get("id")).longValue();
            List<String> values = jdbc.queryForList("SELECT name FROM it_option WHERE tenant_id=? AND store_id=? AND group_id=? AND deleted_at IS NULL ORDER BY sort,id", String.class, TenantContext.tenantId(), TenantContext.storeId(), gid);
            return new OptionGroupVO(gid, String.valueOf(g.get("name")), ((Number) g.get("selectionType")).intValue(), values, ((Number) g.get("sort")).intValue());
        }).toList();
    }

    private void saveSkus(Long itemId, List<SkuInput> skus) {
        if (skus == null) return;
        for (SkuInput s : skus) {
            SkuEntity sku = new SkuEntity();
            sku.tenantId = TenantContext.tenantId(); sku.storeId = TenantContext.storeId();
            sku.itemId = itemId; sku.skuCode = s.skuCode(); sku.specsJson = s.specsJson();
            sku.cashPriceCent = s.cashPriceCent(); sku.unitsPrice = s.unitsPrice();
            sku.drinkCardItemId = s.drinkCardItemId();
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

    private boolean isStoreCard(String type) {
        return "GAME_CARD".equals(type) || "DRINK_CARD".equals(type);
    }

    private void validateType(String type) {
        if (!List.of("GAME_CARD", "DRINK_CARD", "PRODUCT", "PACKAGE", "GIFT", "PHYSICAL", "FRAGMENT").contains(type)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "非法商品类型");
        }
    }

    private void validateDrink(ItemRequest req) {
        if (!"PRODUCT".equals(req.itemType())) return;
        boolean enabled = req.sellStatus() == null || req.sellStatus() == 1;
        if (enabled && (req.skus() == null || req.skus().isEmpty())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "启用饮品必须至少配置一个酒卡结算规格");
        }
        if (req.skus() == null) return;
        for (SkuInput sku : req.skus()) {
            if (sku.unitsPrice() == null || sku.unitsPrice() <= 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "饮品酒卡价须为正整数 Units");
            }
            if (sku.drinkCardItemId() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "饮品规格必须选择结算酒卡");
            }
            ItemEntity card = itemMapper.findOne(sku.drinkCardItemId(), TenantContext.tenantId(), TenantContext.storeId());
            if (card == null || !"DRINK_CARD".equals(card.itemType) || card.sellStatus == null || card.sellStatus != 1) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "结算酒卡不存在、跨店或已停用");
            }
        }
    }

    private void validatePackage(ItemRequest req) {
        if (!"PACKAGE".equals(req.itemType())) return;
        if (req.skus() == null || req.skus().size() != 1 || req.skus().get(0).cashPriceCent() == null
                || req.skus().get(0).cashPriceCent() <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐必须配置正数价格和单一规格");
        }
        if (req.components() == null || req.components().size() != 2) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐必须配置游戏卡和酒卡");
        }
        boolean game = false, drink = false;
        for (ComponentInput c : req.components()) {
            if (c.quantity() == null || c.quantity() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐卡数必须大于 0");
            ItemEntity item = itemMapper.findOne(c.compItemId(), TenantContext.tenantId(), TenantContext.storeId());
            if (item == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐道具不属于当前门店");
            if ("GAME_CARD".equals(c.compType()) && "GAME_CARD".equals(item.itemType)) game = true;
            else if ("DRINK_CARD".equals(c.compType()) && "DRINK_CARD".equals(item.itemType)) drink = true;
            else throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐组件类型不正确");
        }
        if (!game || !drink) throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐必须各含游戏卡和酒卡");
    }

    private ItemVO toVO(ItemEntity i) {
        List<SkuVO> skus = skuMapper.listByItem(i.tenantId, i.storeId, i.id).stream()
                .map(s -> new SkuVO(s.id, s.skuCode, s.specsJson, s.cashPriceCent, s.unitsPrice, s.drinkCardItemId)).toList();
        List<ComponentVO> comps = componentMapper.listByPackage(i.tenantId, i.storeId, i.id).stream()
                .map(c -> new ComponentVO(c.id, c.compItemId, c.compType, c.quantity, c.expireDays)).toList();
        return new ItemVO(i.id, i.itemType, i.categoryId, i.name, i.unit, i.description, i.iconUrl, i.sellStatus, i.isCore, i.sort, skus, comps, optionGroups(i.id));
    }
}
