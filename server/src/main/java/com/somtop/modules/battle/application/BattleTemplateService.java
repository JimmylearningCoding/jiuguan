package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    public BattleTemplateService(TemplateMapper templateMapper, RoomMapper roomMapper, BoothMapper boothMapper,
                                 ObjectMapper objectMapper, AuditService auditService) {
        this.templateMapper = templateMapper;
        this.roomMapper = roomMapper;
        this.boothMapper = boothMapper;
        this.objectMapper = objectMapper;
        this.auditService = auditService;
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
        t.name = req.name(); t.code = req.code(); t.battleType = req.battleType(); t.tableMode = req.tableMode();
        t.status = 1; t.templateVersion = 1;
        t.configJson = json(req.config());
        templateMapper.insert(t);
        templateMapper.insertVersion(t.tenantId, t.storeId, t.id, t.templateVersion, t.configJson);
        auditService.record("BATTLE_TEMPLATE_CREATE", "TEMPLATE", t.id, 1, Map.of("name", t.name, "code", t.code));
        return toVO(t);
    }

    @Transactional
    public TemplateVO update(Long id, TemplateRequest req) {
        BattleTemplateEntity t = templateMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (t == null) throw new BusinessException(ErrorCode.NOT_FOUND, "模板不存在");
        t.name = req.name(); t.code = req.code(); t.battleType = req.battleType(); t.tableMode = req.tableMode();
        t.configJson = json(req.config());
        t.templateVersion = t.templateVersion == null ? 2 : t.templateVersion + 1;
        templateMapper.updateById(t);
        templateMapper.insertVersion(t.tenantId, t.storeId, t.id, t.templateVersion, t.configJson);
        auditService.record("BATTLE_TEMPLATE_UPDATE", "TEMPLATE", t.id, 1, Map.of("name", t.name, "version", t.templateVersion));
        return toVO(t);
    }

    public List<RoomVO> rooms() {
        return roomMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .map(r -> new RoomVO(r.id, r.name, r.seatCount, r.status)).toList();
    }

    @Transactional
    public RoomVO createRoom(RoomRequest req) {
        RoomEntity r = new RoomEntity();
        r.tenantId = TenantContext.tenantId(); r.storeId = TenantContext.storeId();
        r.name = req.name(); r.seatCount = req.seatCount() == null ? 9 : req.seatCount();
        r.status = req.status() == null ? 1 : req.status();
        roomMapper.insert(r);
        auditService.record("BATTLE_ROOM_CREATE", "ROOM", r.id, 1, Map.of("name", r.name));
        return new RoomVO(r.id, r.name, r.seatCount, r.status);
    }

    public List<BoothVO> booths() {
        return boothMapper.listByStore(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .map(b -> new BoothVO(b.id, b.name, b.sort, b.status)).toList();
    }

    @Transactional
    public BoothVO createBooth(BoothRequest req) {
        BoothEntity b = new BoothEntity();
        b.tenantId = TenantContext.tenantId(); b.storeId = TenantContext.storeId();
        b.name = req.name(); b.sort = req.sort() == null ? 0 : req.sort();
        b.status = req.status() == null ? 1 : req.status();
        boothMapper.insert(b);
        auditService.record("BATTLE_BOOTH_CREATE", "BOOTH", b.id, 1, Map.of("name", b.name));
        return new BoothVO(b.id, b.name, b.sort, b.status);
    }

    private TemplateVO toVO(BattleTemplateEntity t) {
        return new TemplateVO(t.id, t.name, t.code, t.battleType, t.tableMode, t.status, t.templateVersion, parse(t.configJson));
    }

    private JsonNode parse(String json) {
        try { return objectMapper.readTree(json == null ? "{}" : json); } catch (Exception e) { return objectMapper.createObjectNode(); }
    }

    private String json(JsonNode node) {
        try { return objectMapper.writeValueAsString(node == null ? objectMapper.createObjectNode() : node); }
        catch (Exception e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "模板配置不是合法 JSON"); }
    }
}
