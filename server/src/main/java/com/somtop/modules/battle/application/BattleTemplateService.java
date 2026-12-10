package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.*;
import com.somtop.modules.battle.domain.BattleTemplateEntity;
import com.somtop.modules.battle.domain.BoothEntity;
import com.somtop.modules.battle.domain.RoomEntity;
import com.somtop.modules.battle.infrastructure.BoothMapper;
import com.somtop.modules.battle.infrastructure.RoomMapper;
import com.somtop.modules.battle.infrastructure.TemplateMapper;
import com.somtop.modules.item.infrastructure.ItemMapper;
import com.somtop.modules.item.domain.ItemEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class BattleTemplateService {
    private final TemplateMapper templateMapper;
    private final RoomMapper roomMapper;
    private final BoothMapper boothMapper;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;
    private final ItemMapper itemMapper;

    public BattleTemplateService(TemplateMapper templateMapper, RoomMapper roomMapper, BoothMapper boothMapper,
                                 ObjectMapper objectMapper, AuditService auditService, ItemMapper itemMapper) {
        this.templateMapper = templateMapper;
        this.roomMapper = roomMapper;
        this.boothMapper = boothMapper;
        this.objectMapper = objectMapper;
        this.auditService = auditService;
        this.itemMapper = itemMapper;
    }

    public List<TemplateVO> templates() {
        return templateMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .map(this::toVO).toList();
    }

    public TemplateVO template(Long id) {
        BattleTemplateEntity t = templateMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (t == null) throw new BusinessException(ErrorCode.NOT_FOUND, "模板不存在");
        return toVO(t);
    }

    @Transactional
    public TemplateVO create(TemplateRequest req) {
        BattleTemplateEntity t = new BattleTemplateEntity();
        t.tenantId = TenantContext.tenantId(); t.storeId = TenantContext.storeId();
        t.name = req.name().trim();
        t.modelId = req.modelId() != null ? req.modelId() : nextModelId();
        t.code = req.code() == null || req.code().isBlank() ? String.format("TPL-%03d", t.modelId) : req.code().trim();
        t.battleType = normalizeType(req.battleType());
        t.tableMode = normalizeMode(req.tableMode(), t.battleType);
        t.status = req.status() == null ? 1 : (req.status() == 0 ? 0 : 1);
        t.templateVersion = 1;
        t.configJson = json(normalizeConfig(req.config() == null ? defaultConfig(t) : req.config(), t));
        templateMapper.insert(t);
        templateMapper.insertVersion(t.tenantId, t.storeId, t.id, t.templateVersion, t.configJson);
        auditService.record("BATTLE_TEMPLATE_CREATE", "TEMPLATE", t.id, 1, Map.of("name", t.name, "modelId", t.modelId));
        return toVO(t);
    }

    @Transactional
    public TemplateVO update(Long id, TemplateRequest req) {
        BattleTemplateEntity t = templateMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (t == null) throw new BusinessException(ErrorCode.NOT_FOUND, "模板不存在");
        t.name = req.name().trim();
        if (req.code() != null && !req.code().isBlank()) t.code = req.code().trim();
        t.battleType = normalizeType(req.battleType());
        t.tableMode = normalizeMode(req.tableMode(), t.battleType);
        if (req.status() != null) t.status = req.status() == 0 ? 0 : 1;
        t.configJson = json(normalizeConfig(req.config() == null ? parse(t.configJson) : req.config(), t));
        t.templateVersion = t.templateVersion == null ? 2 : t.templateVersion + 1;
        templateMapper.updateById(t);
        templateMapper.insertVersion(t.tenantId, t.storeId, t.id, t.templateVersion, t.configJson);
        auditService.record("BATTLE_TEMPLATE_UPDATE", "TEMPLATE", t.id, 1, Map.of("name", t.name, "version", t.templateVersion));
        return toVO(t);
    }

    @Transactional
    public TemplateVO updateStatus(Long id, TemplateStatusRequest req) {
        BattleTemplateEntity t = templateMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (t == null) throw new BusinessException(ErrorCode.NOT_FOUND, "模板不存在");
        int status = req.enabled() != null ? (req.enabled() ? 1 : 0) : (req.status() != null ? (req.status() == 0 ? 0 : 1) : 1);
        t.status = status;
        ObjectNode cfg = (ObjectNode) parse(t.configJson);
        cfg.put("enabled", status == 1);
        t.configJson = cfg.toString();
        templateMapper.updateById(t);
        auditService.record("BATTLE_TEMPLATE_STATUS", "TEMPLATE", t.id, 1, Map.of("status", status));
        return toVO(t);
    }

    @Transactional
    public List<TemplateVO> initializeDefaults() {
        if (!templateMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).isEmpty()) return templates();
        String[][] defaults = {{"听雨赛", "LEAGUE"}, {"午场欢乐赛", "ENTERTAINMENT"}, {"高阶赛", "HIGH_STAKES"}};
        for (String[] d : defaults) {
            TemplateRequest req = new TemplateRequest(d[0], null, null, d[1], d[1].equals("LEAGUE") ? "MULTI" : "SINGLE", 1, null);
            create(req);
        }
        return templates();
    }

    public List<RoomVO> rooms() {
        return roomMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .map(r -> new RoomVO(r.id, r.tableNo, r.name, r.seatCount, r.status, r.createAdminName, r.createTime)).toList();
    }

    @Transactional
    public RoomVO createRoom(RoomRequest req) {
        RoomEntity r = new RoomEntity();
        r.tenantId = TenantContext.tenantId(); r.storeId = TenantContext.storeId();
        r.tableNo = req.tableId() != null ? req.tableId() : nextTableNo();
        r.name = req.name(); r.seatCount = req.seatCount() == null ? 9 : req.seatCount();
        r.status = req.status() == null ? 1 : req.status();
        r.createdBy = TenantContext.userId();
        roomMapper.insert(r);
        auditService.record("BATTLE_ROOM_CREATE", "ROOM", r.id, 1, Map.of("name", r.name, "tableNo", r.tableNo));
        return new RoomVO(r.id, r.tableNo, r.name, r.seatCount, r.status, null, null);
    }

    public List<BoothVO> booths() {
        return boothMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .map(b -> new BoothVO(b.id, b.boothNo, b.name, b.sort, b.status, b.createAdminName, b.createTime)).toList();
    }

    @Transactional
    public BoothVO createBooth(BoothRequest req) {
        BoothEntity b = new BoothEntity();
        b.tenantId = TenantContext.tenantId(); b.storeId = TenantContext.storeId();
        b.boothNo = req.boothNo() != null ? req.boothNo() : nextBoothNo();
        b.name = req.name(); b.sort = req.sort() == null ? 0 : req.sort();
        b.status = req.status() == null ? 1 : req.status();
        b.createdBy = TenantContext.userId();
        boothMapper.insert(b);
        auditService.record("BATTLE_BOOTH_CREATE", "BOOTH", b.id, 1, Map.of("name", b.name, "boothNo", b.boothNo));
        return new BoothVO(b.id, b.boothNo, b.name, b.sort, b.status, null, null);
    }

    @Transactional
    public void deleteRoom(Long id) {
        RoomEntity r = roomMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (r == null) throw new BusinessException(ErrorCode.NOT_FOUND, "牌桌不存在");
        if (roomMapper.countActiveUsage(TenantContext.tenantId(), TenantContext.storeId(), id) > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "未开始或进行中的比赛引用了该牌桌，无法删除");
        }
        r.status = 0;
        roomMapper.deleteById(r);
        auditService.record("BATTLE_ROOM_DELETE", "ROOM", id, 2, Map.of("name", r.name));
    }

    @Transactional
    public BoothVO updateBooth(Long id, BoothRequest req) {
        BoothEntity b = boothMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (b == null) throw new BusinessException(ErrorCode.NOT_FOUND, "卡座不存在");
        if (req.boothNo() != null) b.boothNo = req.boothNo();
        b.name = req.name(); if (req.sort() != null) b.sort = req.sort(); if (req.status() != null) b.status = req.status();
        boothMapper.updateById(b);
        auditService.record("BATTLE_BOOTH_UPDATE", "BOOTH", id, 1, Map.of("name", b.name));
        return new BoothVO(b.id, b.boothNo, b.name, b.sort, b.status, null, null);
    }

    @Transactional
    public void deleteBooth(Long id) {
        BoothEntity b = boothMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (b == null) throw new BusinessException(ErrorCode.NOT_FOUND, "卡座不存在");
        boothMapper.deleteById(b);
        auditService.record("BATTLE_BOOTH_DELETE", "BOOTH", id, 2, Map.of("name", b.name));
    }

    private int nextTableNo() {
        Integer max = roomMapper.maxTableNo(TenantContext.tenantId(), TenantContext.storeId());
        return (max == null ? 0 : max) + 1;
    }

    private int nextBoothNo() {
        Integer max = boothMapper.maxBoothNo(TenantContext.tenantId(), TenantContext.storeId());
        return (max == null ? 0 : max) + 1;
    }

    private TemplateVO toVO(BattleTemplateEntity t) {
        return new TemplateVO(t.id, t.modelId, t.name, t.code, t.battleType, t.tableMode, t.status,
                t.templateVersion, parse(t.configJson));
    }

    private int nextModelId() {
        Integer max = templateMapper.maxModelId(TenantContext.tenantId(), TenantContext.storeId());
        return (max == null ? 0 : max) + 1;
    }

    private String normalizeType(String type) {
        if (type == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择比赛类型");
        return switch (type.trim().toUpperCase()) {
            case "SNG" -> "SNG";
            case "MTT" -> "MTT";
            case "1", "LEAGUE" -> "LEAGUE";
            case "3", "ENTERTAINMENT", "CASUAL" -> "ENTERTAINMENT";
            case "4", "HIGH", "HIGH_STAKES", "HIGHSTAKES" -> "HIGH_STAKES";
            default -> throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的比赛类型");
        };
    }

    private String normalizeMode(String mode, String type) {
        if (!"LEAGUE".equals(type) && !"MTT".equals(type)) return "SINGLE";
        return mode != null && mode.equalsIgnoreCase("MULTI") ? "MULTI" : "SINGLE";
    }

    private JsonNode normalizeConfig(JsonNode node, BattleTemplateEntity t) {
        ObjectNode cfg = node.isObject() ? (ObjectNode) node.deepCopy() : objectMapper.createObjectNode();
        cfg.put("battleType", "LEAGUE".equals(t.battleType) || "MTT".equals(t.battleType) ? 1 : ("HIGH_STAKES".equals(t.battleType) ? 4 : 3));
        cfg.put("tableMode", "MULTI".equals(t.tableMode) ? "multi" : "single");
        cfg.put("enabled", t.status == 1);
        if ("SNG".equals(t.battleType) || "MTT".equals(t.battleType)) {
            JsonNode card = cfg.path("gameCard");
            if (!card.isObject() || !card.path("itemId").isIntegralNumber() || card.path("itemId").asLong() <= 0
                    || card.path("entryQty").asInt() < 1 || card.path("rebuyQty").asInt() < 0
                    || card.path("addOnQty").asInt() < 0
                    || !card.path("entryQty").isIntegralNumber()
                    || !card.path("rebuyQty").isIntegralNumber()
                    || !card.path("addOnQty").isIntegralNumber()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "请配置游戏卡道具和报名/Rebuy/Add-on 所需张数");
            }
            ItemEntity item = itemMapper.findOne(card.path("itemId").asLong(), t.tenantId, t.storeId);
            if (item == null || !"TICKET".equals(item.itemType)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "游戏卡道具不存在或类型不正确");
            }
            JsonNode chips = cfg.path("chipConfig");
            for (String field : List.of("initial", "rebuyChips", "addOnChips")) {
                if (!chips.path(field).isIntegralNumber() || chips.path(field).asLong() <= 0) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "请配置报名、Rebuy 和 Add-on 的正整数筹码数量");
                }
            }
            JsonNode rules = cfg.path("liveEventRules");
            for (String field : List.of("rebuyLimit", "addOnLimit", "rebuyCutoffMinutes", "addOnCutoffMinutes")) {
                if (!rules.path(field).isIntegralNumber() || rules.path(field).asLong() < 0 || rules.path(field).asLong() > Integer.MAX_VALUE) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "请配置 Rebuy/Add-on 的非负整数次数和开局后截止分钟数");
                }
            }
        }
        if (!cfg.has("settlementMode")) cfg.put("settlementMode", "auto");
        if (!cfg.has("rewardRanks")) cfg.put("rewardRanks", 0);
        if (!cfg.has("entryTicket")) cfg.set("entryTicket", objectMapper.createObjectNode()
                .put("displayItemId", 1).put("displayCount", 1));
        if (!cfg.has("rebuyOptions")) cfg.set("rebuyOptions", objectMapper.createArrayNode());
        if (!cfg.has("rewardsByRank")) cfg.set("rewardsByRank", objectMapper.createArrayNode());
        if (!cfg.has("chipConfig")) cfg.set("chipConfig", objectMapper.createObjectNode().put("name", "标准筹码").put("initial", 20000));
        return cfg;
    }

    private JsonNode defaultConfig(BattleTemplateEntity t) {
        ObjectNode cfg = objectMapper.createObjectNode();
        cfg.put("battleType", "LEAGUE".equals(t.battleType) || "MTT".equals(t.battleType) ? 1 : ("HIGH_STAKES".equals(t.battleType) ? 4 : 3));
        cfg.put("tableMode", "MULTI".equals(t.tableMode) ? "multi" : "single");
        cfg.put("enabled", t.status == 1);
        cfg.put("settlementMode", "auto");
        cfg.put("rewardRanks", 0);
        cfg.put("modularEnabled", true);
        cfg.set("entryTicket", objectMapper.createObjectNode().put("displayItemId", 1).put("displayCount", 1));
        cfg.set("rebuyOptions", objectMapper.createArrayNode());
        cfg.set("rewardsByRank", objectMapper.createArrayNode());
        cfg.set("chipConfig", objectMapper.createObjectNode().put("name", "标准筹码").put("initial", 20000));
        cfg.set("blind", objectMapper.createArrayNode());
        return cfg;
    }

    private JsonNode parse(String json) {
        try { return objectMapper.readTree(json == null ? "{}" : json); } catch (Exception e) { return objectMapper.createObjectNode(); }
    }

    private String json(JsonNode node) {
        try { return objectMapper.writeValueAsString(node == null ? objectMapper.createObjectNode() : node); }
        catch (Exception e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "模板配置不是合法 JSON"); }
    }
}
