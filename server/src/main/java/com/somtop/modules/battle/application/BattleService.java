package com.somtop.modules.battle.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.*;
import com.somtop.modules.battle.domain.*;
import com.somtop.modules.battle.infrastructure.*;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.rank.application.RankRewardService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BattleService {
    private final BattleMapper battleMapper;
    private final BattleTableMapper tableMapper;
    private final BattlePlayerMapper playerMapper;
    private final BattleActionMapper actionMapper;
    private final WorkLogMapper workLogMapper;
    private final TemplateMapper templateMapper;
    private final RoomMapper roomMapper;
    private final PlayerMapper appPlayerMapper;
    private final AssetService assetService;
    private final MembershipMapper membershipMapper;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;
    private final RankRewardService rankRewardService;
    private final JdbcTemplate jdbc;

    public BattleService(BattleMapper battleMapper, BattleTableMapper tableMapper, BattlePlayerMapper playerMapper,
                         BattleActionMapper actionMapper, WorkLogMapper workLogMapper, TemplateMapper templateMapper,
                         RoomMapper roomMapper, PlayerMapper appPlayerMapper, AssetService assetService,
                         MembershipMapper membershipMapper, ObjectMapper objectMapper, AuditService auditService,
                         RankRewardService rankRewardService, JdbcTemplate jdbc) {
        this.battleMapper = battleMapper;
        this.tableMapper = tableMapper;
        this.playerMapper = playerMapper;
        this.actionMapper = actionMapper;
        this.workLogMapper = workLogMapper;
        this.templateMapper = templateMapper;
        this.roomMapper = roomMapper;
        this.appPlayerMapper = appPlayerMapper;
        this.assetService = assetService;
        this.membershipMapper = membershipMapper;
        this.objectMapper = objectMapper;
        this.auditService = auditService;
        this.rankRewardService = rankRewardService;
        this.jdbc = jdbc;
    }

    public Map<String, Object> page(Integer status, Long battleId, Long templateId, String playerSid,
                                    String createdFrom, String createdTo, int page, int pageSize) {
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        LocalDateTime from = parseDate(createdFrom, false), to = parseDate(createdTo, true);
        List<BattleVO> rows = battleMapper.page(TenantContext.tenantId(), TenantContext.storeId(), status, battleId,
                        templateId, blank(playerSid), from, to, (p - 1) * size, size)
                .stream().map(this::toVO).toList();
        return Map.of("rows", rows, "total", battleMapper.count(TenantContext.tenantId(), TenantContext.storeId(), status,
                battleId, templateId, blank(playerSid), from, to), "page", p, "pageSize", size);
    }

    private LocalDateTime parseDate(String value, boolean end) {
        if (value == null || value.isBlank()) return null;
        try {
            LocalDateTime d = LocalDateTime.parse(value.length() == 10 ? value + (end ? "T23:59:59" : "T00:00:00") : value.replace(' ', 'T'));
            return d;
        } catch (Exception e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "日期格式不正确"); }
    }

    private String blank(String value) { return value == null || value.isBlank() ? null : value; }

    public BattleDetailVO detail(Long id) {
        BattleEntity battle = battleMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        List<BattleTableVO> tables = tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), id)
                .stream().map(t -> new BattleTableVO(t.id, t.roomId, t.tableName, t.seatCount)).toList();
        List<PlayerVO> players = playerMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), id)
                .stream().map(p -> new PlayerVO(p.id, p.playerId, p.sid, p.name, p.phone, p.tableId, p.seatNo,
                        p.status, p.rebuyCount, p.rankNo, p.score, p.ticketStatus)).toList();
        JsonNode snapshot = parse(battle.snapshotJson);
        JsonNode config = snapshot.path("config");
        List<Long> roomIds = new ArrayList<>();
        snapshot.path("roomIds").forEach(n -> roomIds.add(n.asLong()));
        return new BattleDetailVO(toVO(battle), tables, players, config, roomIds);
    }

    @Transactional
    public BattleDetailVO create(CreateBattleRequest req, String idemKey) {
        if (idemKey != null && !idemKey.isBlank()) {
            BattleActionEntity previous = actionMapper.findByIdem(idemKey);
            if (previous != null) return priorCreate(previous);
        }
        BattleTemplateEntity template = templateMapper.findOne(req.templateId(), TenantContext.tenantId(), TenantContext.storeId());
        if (template == null || template.status == null || template.status != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛模板不可用");
        }
        if (req.roomIds() == null || req.roomIds().stream().anyMatch(Objects::isNull)
                || req.roomIds().stream().distinct().count() != req.roomIds().size()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "牌桌不能重复或为空");
        }
        if (("SINGLE".equalsIgnoreCase(template.tableMode) && req.roomIds().size() != 1)
                || ("MULTI".equalsIgnoreCase(template.tableMode) && req.roomIds().size() < 2)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "牌桌数量与比赛模板不符");
        }
        if (req.openTime() != null && req.startTime() != null && !req.startTime().isAfter(req.openTime())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "开局时间必须晚于开放报名时间");
        }
        List<RoomEntity> rooms = new ArrayList<>();
        // 按 ID 顺序锁牌桌，避免两次并发建赛各自通过占用检查。
        for (Long roomId : req.roomIds().stream().sorted().toList()) {
            RoomEntity room = roomMapper.lockOne(roomId, TenantContext.tenantId(), TenantContext.storeId());
            if (room == null || room.status == null || room.status != 1) throw new BusinessException(ErrorCode.BAD_REQUEST, "牌桌不存在");
            if (idemKey != null && !idemKey.isBlank()) {
                BattleActionEntity previous = actionMapper.findByIdem(idemKey);
                if (previous != null) return priorCreate(previous);
            }
            if (battleMapper.countActiveByRoom(TenantContext.tenantId(), TenantContext.storeId(), roomId) > 0) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "牌桌已被进行中的比赛占用：" + room.name);
            }
            rooms.add(room);
        }
        ObjectNode snapshot = objectMapper.createObjectNode();
        snapshot.set("config", parse(template.configJson));
        ArrayNode roomIds = snapshot.putArray("roomIds");
        rooms.forEach(r -> roomIds.add(r.id));
        snapshot.put("templateName", template.name);
        BattleEntity battle = new BattleEntity();
        battle.tenantId = TenantContext.tenantId(); battle.storeId = TenantContext.storeId();
        battle.templateId = template.id; battle.templateVersion = template.templateVersion;
        battle.name = req.name(); battle.status = 0;
        battle.roomName = rooms.stream().map(r -> r.name).collect(Collectors.joining(" / "));
        battle.openTime = req.openTime(); battle.startTime = req.startTime(); battle.expectedStartAt = req.startTime(); battle.createdBy = TenantContext.userId();
        battle.remark = req.remark();
        battle.snapshotJson = snapshot.toString();
        battleMapper.insert(battle);
        for (RoomEntity room : rooms) {
            BattleTableEntity table = new BattleTableEntity();
            table.tenantId = battle.tenantId; table.storeId = battle.storeId; table.battleId = battle.id;
            table.roomId = room.id; table.tableName = room.name; table.seatCount = room.seatCount;
            tableMapper.insert(table);
        }
        action(battle.id, null, "CREATE", Map.of("templateId", template.id, "rooms", req.roomIds()), idemKey);
        auditService.record("BATTLE_CREATE", "BATTLE", battle.id, 1, Map.of("name", battle.name, "templateId", template.id));
        return detail(battle.id);
    }

    private BattleDetailVO priorCreate(BattleActionEntity previous) {
        if (!"CREATE".equals(previous.actionType) || !Objects.equals(previous.tenantId, TenantContext.tenantId())
                || !Objects.equals(previous.storeId, TenantContext.storeId())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "幂等键已被其他操作使用");
        }
        return detail(previous.battleId);
    }

    @Transactional
    public BattleDetailVO open(Long id) {
        BattleEntity battle = lock(id);
        requireStatus(battle, 0, "只有未开始比赛可开放落座");
        battle.status = 1;
        if (battle.openTime == null) battle.openTime = LocalDateTime.now();
        battleMapper.updateById(battle);
        action(id, null, "OPEN_SEATING", Map.of(), null);
        return detail(id);
    }

    @Transactional
    public BattleDetailVO start(Long id) {
        BattleEntity battle = lock(id);
        requireStatus(battle, 1, "只有开放落座中的比赛可开局");
        if (playerMapper.countSeated(TenantContext.tenantId(), TenantContext.storeId(), id) == 0) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "至少 1 人落座才能开局");
        }
        battle.status = 2; battle.startTime = LocalDateTime.now();
        battleMapper.updateById(battle);
        workLog(battle);
        action(id, null, "START", Map.of(), null);
        return detail(id);
    }

    @Transactional
    public BattleDetailVO join(Long id, JoinRequest req) {
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), req.sid());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return joinPlayer(id, player, false);
    }

    @Transactional
    public void joinCustomer(Long id) {
        PlayerEntity player = appPlayerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家资产尚未开通");
        joinPlayer(id, player, true);
    }

    private BattleDetailVO joinPlayer(Long id, PlayerEntity player, boolean selfService) {
        BattleEntity battle = lock(id);
        if (battle.status != 0 && battle.status != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前状态不可报名");
        BattlePlayerEntity existing = playerMapper.find(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (existing != null) return detail(id);
        if (selfService && battle.openTime != null && LocalDateTime.now().isBefore(battle.openTime))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "报名尚未开放");
        if (selfService && battle.startTime != null && !LocalDateTime.now().isBefore(battle.startTime))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "报名已截止");

        int capacity = tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), id).stream()
                .mapToInt(t -> t.seatCount).sum();
        if (capacity > 0 && playerMapper.countByBattle(TenantContext.tenantId(), TenantContext.storeId(), id) >= capacity) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛名额已满");
        }

        BattleConfig config = config(battle);
        String ticketStatus = "UNPAID";
        JsonNode gameCard = parse(battle.snapshotJson).path("config").path("gameCard");
        if (gameCard.isObject()) {
            long itemId = gameCard.path("itemId").asLong(0);
            int qty = gameCard.path("entryQty").asInt(0);
            if (itemId <= 0 || qty <= 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛游戏卡配置无效");
            assetService.consumeItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                    itemId, qty, "BATTLE_JOIN", "BATTLE-" + id,
                    "battle:" + id + ":join:" + player.id, "比赛报名扣游戏卡");
            ticketStatus = "PAID";
        } else if (selfService) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该比赛尚未配置游戏卡报名");
        } else if (config.ticketItemId() != null) {
            try {
                assetService.consumeItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                        config.ticketItemId(), config.ticketQtyOrDefault(), "BATTLE_JOIN", "BATTLE-" + id,
                        "battle:" + id + ":join:" + player.id, "比赛报名扣票");
                ticketStatus = "PAID";
            } catch (BusinessException e) {
                if (config.allowDebtOrDefault()) {
                    assetService.createDebtForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                            config.ticketQtyOrDefault() * 100L, "ADMISSION", "BATTLE-" + id, "比赛报名欠费");
                    ticketStatus = "DEBT";
                } else {
                    throw e;
                }
            }
        }
        BattlePlayerEntity bp = new BattlePlayerEntity();
        bp.tenantId = battle.tenantId; bp.storeId = battle.storeId; bp.battleId = id;
        bp.playerId = player.id; bp.status = 0; bp.rebuyCount = 0; bp.rankNo = null; bp.score = 0;
        bp.ticketStatus = ticketStatus; bp.joinedAt = LocalDateTime.now(); bp.version = 1;
        playerMapper.insert(bp);
        action(id, player.id, "JOIN", Map.of("sid", player.sid, "ticketStatus", ticketStatus), null);
        auditService.record("BATTLE_JOIN", "BATTLE", id, 1, Map.of("playerId", player.id, "ticketStatus", ticketStatus));
        return detail(id);
    }

    @Transactional
    public BattleDetailVO seat(Long id, String sid, SeatRequest req) {
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return seatPlayer(id, player, req, false);
    }

    @Transactional
    public void seatCustomer(Long id, SeatRequest req, Long roomId) {
        PlayerEntity player = appPlayerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家资产尚未开通");
        seatPlayer(id, player, req, true, roomId);
    }

    private BattleDetailVO seatPlayer(Long id, PlayerEntity player, SeatRequest req, boolean selfService) {
        return seatPlayer(id, player, req, selfService, null);
    }

    private BattleDetailVO seatPlayer(Long id, PlayerEntity player, SeatRequest req, boolean selfService, Long roomId) {
        BattleEntity battle = lock(id);
        if (battle.status != 1 && (selfService || battle.status != 2))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "仅开放落座时可选座");
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (bp == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家未报名");
        if (bp.status == 3 || bp.status == 4) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家已退赛/移除");
        BattleTableEntity table = tableMapper.findOne(req.tableId(), TenantContext.tenantId(), TenantContext.storeId(), id);
        if (table == null || (selfService && !Objects.equals(table.roomId, roomId)))
            throw new BusinessException(ErrorCode.NOT_FOUND, "二维码对应的牌桌不属于本场比赛");
        if (req.seatNo() < 1 || req.seatNo() > table.seatCount) throw new BusinessException(ErrorCode.BAD_REQUEST, "座位号越界");
        if (bp.tableId != null) {
            if (bp.status == 1 && Objects.equals(bp.tableId, table.id) && Objects.equals(bp.seatNo, req.seatNo())) return detail(id);
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家已有座位，请联系店长处理换座");
        }
        if (selfService && bp.status != 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前参赛状态不可自行落座");
        if (!playerMapper.lockOccupiedSeat(TenantContext.tenantId(), TenantContext.storeId(), id, table.id, req.seatNo()).isEmpty()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "座位已占用");
        }
        bp.tableId = table.id; bp.seatNo = req.seatNo(); bp.status = 1; bp.seatedAt = LocalDateTime.now();
        playerMapper.updateById(bp);
        action(id, player.id, "SEAT", Map.of("tableId", table.id, "seatNo", req.seatNo()), null);
        return detail(id);
    }

    @Transactional
    public BattleDetailVO rebuy(Long id, RebuyRequest req, String idemKey) {
        BattleActionEntity idem = requireIdem(idemKey);
        if (idem != null) return detail(id);
        BattleEntity battle = lock(id);
        requireStatus(battle, 2, "只有进行中的比赛可 Rebuy");
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), req.sid());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (bp == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家未报名");
        if (bp.status == 3 || bp.status == 4) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家已退赛/移除");
        BattleConfig config = config(battle);
        int limit = config.rebuyLimitOrDefault();
        int storeLimit = storeRebuyLimit();
        if (storeLimit > 0 && (limit <= 0 || storeLimit < limit)) limit = storeLimit;
        if (limit > 0 && bp.rebuyCount >= limit) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Rebuy 次数已达上限");
        }
        if (config.rebuyItemId() != null) {
            try {
                assetService.consumeItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                        config.rebuyItemId(), config.rebuyQtyOrDefault(), "REBUY", "BATTLE-" + id,
                        "battle:" + id + ":rebuy:" + player.id + ":" + (bp.rebuyCount + 1), "比赛 Rebuy 扣票");
            } catch (BusinessException e) {
                if (config.allowDebtOrDefault()) {
                    assetService.createDebtForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                            config.rebuyQtyOrDefault() * 100L, "REBUY", "BATTLE-" + id, "比赛 Rebuy 欠费");
                } else {
                    throw e;
                }
            }
        }
        bp.rebuyCount = bp.rebuyCount + 1; bp.status = 1;
        playerMapper.updateById(bp);
        action(id, player.id, "REBUY", Map.of("rebuyCount", bp.rebuyCount), idemKey);
        auditService.record("BATTLE_REBUY", "BATTLE", id, 1, Map.of("playerId", player.id, "rebuyCount", bp.rebuyCount));
        return detail(id);
    }

    @Transactional
    public BattleDetailVO drop(Long id, String sid) {
        BattleEntity battle = lock(id); requireStatus(battle, 2, "只有进行中的比赛可掉落");
        BattlePlayerEntity bp = requirePlayer(id, sid);
        requireSeated(bp);
        playerMapper.clearSeat(TenantContext.tenantId(), TenantContext.storeId(), id, bp.playerId, 2);
        action(id, bp.playerId, "DROP", Map.of(), null);
        return detail(id);
    }

    @Transactional
    public BattleDetailVO withdraw(Long id, String sid) {
        BattleEntity battle = lock(id);
        if (battle.status != 1 && battle.status != 2) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前状态不可退赛");
        BattlePlayerEntity bp = requirePlayer(id, sid);
        if (bp.status == 3 || bp.status == 4) return detail(id);
        playerMapper.clearSeat(TenantContext.tenantId(), TenantContext.storeId(), id, bp.playerId, 3);
        action(id, bp.playerId, "WITHDRAW", Map.of(), null);
        auditService.record("BATTLE_WITHDRAW", "BATTLE", id, 1, Map.of("playerId", bp.playerId));
        return detail(id);
    }

    private int storeRebuyLimit() {
        try {
            String json = jdbc.queryForObject("SELECT settings_json FROM tn_store WHERE id=? AND tenant_id=? AND deleted_at IS NULL", String.class, TenantContext.storeId(), TenantContext.tenantId());
            JsonNode node = objectMapper.readTree(json);
            return node.path("rebuyLimit").asInt(0);
        } catch (Exception e) { return 0; }
    }

    @Transactional
    public BattleDetailVO settle(Long id, SettlementRequest req, String idemKey) {
        if (idemKey == null || idemKey.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        if (actionMapper.findByIdem(idemKey) != null) return detail(id);
        BattleEntity battle = lock(id);
        requireStatus(battle, 2, "只有进行中的比赛可结算");
        Set<Integer> ranks = new HashSet<>();
        for (RankInput in : req.players()) {
            if (!ranks.add(in.rank())) throw new BusinessException(ErrorCode.BAD_REQUEST, "名次重复");
            BattlePlayerEntity bp = requirePlayer(id, in.sid());
            if (bp.status == 3 || bp.status == 4) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "退赛玩家不能参与排名");
            bp.rankNo = in.rank(); bp.score = in.score() == null ? 0 : in.score();
            playerMapper.updateById(bp);
        }
        BattleConfig config = config(battle);
        if (config.rankRewards() != null) {
            for (RankInput in : req.players()) {
                config.rankRewards().stream().filter(r -> Objects.equals(r.rank(), in.rank())).findFirst().ifPresent(reward -> {
                    if (reward.itemId() != null && reward.qty() != null && reward.qty() > 0) {
                        PlayerEntity p = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), in.sid());
                        if (p != null) {
                            assetService.grantItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), p.id,
                                    reward.itemId(), reward.qty(), "BATTLE_REWARD", "BATTLE-" + id,
                                    "battle:" + id + ":reward:" + p.id, "比赛名次奖励", reward.expireDays());
                        }
                    }
                });
            }
        }
        rankRewardService.grantForSids(req.players().stream().map(RankInput::sid).toList());
        battle.status = 3; battle.endTime = LocalDateTime.now(); battle.settledAt = LocalDateTime.now();
        battleMapper.updateById(battle);
        workLog(battle);
        action(id, null, "SETTLE", Map.of("players", req.players().size()), idemKey);
        auditService.record("BATTLE_SETTLE", "BATTLE", id, 2, Map.of("playerCount", req.players().size()));
        return detail(id);
    }

    @Transactional
    public BattleDetailVO voidBattle(Long id, VoidRequest req, String idemKey) {
        if (idemKey == null || idemKey.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        if (actionMapper.findByIdem(idemKey) != null) return detail(id);
        BattleEntity battle = lock(id);
        if (battle.status == 4) return detail(id);
        if (battle.status == 3 && !isManagerOrOwner()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "已结算比赛作废需店长/老板确认");
        }
        battle.status = 4; battle.voidReason = req.reason(); battle.endTime = LocalDateTime.now();
        battleMapper.updateById(battle);
        action(id, null, "VOID", Map.of("reason", req.reason(), "confirm", Boolean.TRUE.equals(req.confirm())), idemKey);
        auditService.record("BATTLE_VOID", "BATTLE", id, 2, Map.of("reason", req.reason()));
        return detail(id);
    }

    public List<WorkLogVO> workLogs(Long battleId) {
        BattleEntity battle = battleMapper.findOne(battleId, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        return workLogMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), battleId).stream()
                .map(w -> new WorkLogVO(w.id, w.battleId, w.dealerId, w.dealerName, w.minutes, w.status, w.createdAt)).toList();
    }

    @Transactional
    public WorkLogVO updateWorkLog(Long battleId, Long logId, WorkLogUpdateRequest req) {
        BattleEntity battle = battleMapper.findOne(battleId, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        WorkLogEntity log = workLogMapper.findById(logId, TenantContext.tenantId(), TenantContext.storeId());
        if (log == null || !Objects.equals(log.battleId, battleId)) throw new BusinessException(ErrorCode.NOT_FOUND, "工时记录不存在");
        int minutes = req.minutes() == null ? log.minutes : Math.max(1, req.minutes());
        int status = req.status() == null ? log.status : (req.status() == 0 ? 0 : 1);
        workLogMapper.updateMinutes(logId, minutes, status, TenantContext.userId());
        auditService.record("BATTLE_WORKLOG_UPDATE", "BATTLE", battleId, 1, Map.of("logId", logId, "minutes", minutes, "status", status));
        return new WorkLogVO(logId, battleId, log.dealerId, null, minutes, status, null);
    }

    private BattleEntity lock(Long id) {
        BattleEntity battle = battleMapper.lock(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        return battle;
    }

    private void requireStatus(BattleEntity battle, int expected, String message) {
        if (battle.status == null || battle.status != expected) throw new BusinessException(ErrorCode.BUSINESS_ERROR, message);
    }

    private BattlePlayerEntity requirePlayer(Long battleId, String sid) {
        PlayerEntity p = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (p == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), battleId, p.id);
        if (bp == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家未报名");
        return bp;
    }

    private void requireSeated(BattlePlayerEntity bp) {
        if (bp.status == null || bp.status != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家未落座");
    }

    private BattleConfig config(BattleEntity battle) {
        try {
            JsonNode root = parse(battle.snapshotJson);
            JsonNode config = root.path("config");
            return objectMapper.treeToValue(config, BattleConfig.class);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "比赛配置损坏");
        }
    }

    private JsonNode parse(String json) {
        try { return objectMapper.readTree(json == null ? "{}" : json); }
        catch (Exception e) { return objectMapper.createObjectNode(); }
    }

    private void action(Long battleId, Long playerId, String type, Map<String, ?> payload, String idemKey) {
        BattleActionEntity a = new BattleActionEntity();
        a.tenantId = TenantContext.tenantId(); a.storeId = TenantContext.storeId();
        a.battleId = battleId; a.playerId = playerId; a.actionType = type;
        try { a.payloadJson = objectMapper.writeValueAsString(payload == null ? Map.of() : payload); } catch (Exception ignored) { a.payloadJson = "{}"; }
        a.operatorId = TenantContext.userId(); a.idempotencyKey = idemKey;
        actionMapper.insert(a);
    }

    private BattleActionEntity requireIdem(String key) {
        if (key == null || key.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        return actionMapper.findByIdem(key);
    }

    private void workLog(BattleEntity battle) {
        LocalDateTime start = battle.startTime == null ? battle.createdAt : battle.startTime;
        long minutes = start == null ? 1 : Math.max(1, Duration.between(start, LocalDateTime.now()).toMinutes());
        WorkLogEntity existing = workLogMapper.find(battle.tenantId, battle.storeId, battle.id, TenantContext.userId());
        if (existing == null) {
            WorkLogEntity log = new WorkLogEntity();
            log.tenantId = battle.tenantId; log.storeId = battle.storeId; log.battleId = battle.id;
            log.dealerId = TenantContext.userId(); log.minutes = (int) minutes; log.status = 0; log.editedBy = TenantContext.userId();
            workLogMapper.insert(log);
        } else {
            workLogMapper.updateMinutes(existing.id, (int) minutes, existing.status, TenantContext.userId());
        }
    }

    private boolean isManagerOrOwner() {
        List<MembershipView> roles = membershipMapper.listByUser(TenantContext.tenantId(), TenantContext.userId());
        return roles.stream().anyMatch(r -> "MANAGER".equals(r.roleKey) || "OWNER".equals(r.roleKey));
    }

    private BattleVO toVO(BattleEntity b) {
        BattleTemplateEntity t = templateMapper.findOne(b.templateId, b.tenantId, b.storeId);
        String templateName = t == null ? "" : t.name;
        String type = t == null ? null : t.battleType;
        String code = t == null ? null : t.code;
        List<BattleTableEntity> tables = tableMapper.listByBattle(b.tenantId, b.storeId, b.id);
        String tableNames = tables.stream().map(x -> x.tableName).collect(Collectors.joining("、"));
        int playerCount = playerMapper.countByBattle(b.tenantId, b.storeId, b.id);
        return new BattleVO(b.id, b.name, b.status, templateName, b.roomName, b.openTime, b.startTime,
                playerCount, tables.size(), type, code, b.templateVersion, tableNames, b.expectedStartAt, b.createdAt,
                b.settledAt, b.endTime, b.createdByName, b.pendingCount == null ? 0 : b.pendingCount,
                b.confirmedCount == null ? 0 : b.confirmedCount, b.remark);
    }

    private BattleVO toVO(BattleView v) {
        return new BattleVO(v.id, v.name, v.status, v.templateName, v.roomName, v.openTime, v.startTime,
                v.playerCount, v.tableCount, v.battleType, v.templateCode, v.templateVersion, v.tableNames, v.expectedStartAt,
                v.createdAt, v.settledAt, v.endTime, v.createdByName, v.pendingCount == null ? 0 : v.pendingCount,
                v.confirmedCount == null ? 0 : v.confirmedCount, v.remark);
    }
}
