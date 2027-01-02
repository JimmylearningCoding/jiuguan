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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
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
    private final BattleTableAssignmentService tableAssignments;
    private final JdbcTemplate jdbc;
    private BattleClockService clockService;

    @Autowired
    public void setClockService(BattleClockService clockService) { this.clockService = clockService; }

    public BattleService(BattleMapper battleMapper, BattleTableMapper tableMapper, BattlePlayerMapper playerMapper,
                         BattleActionMapper actionMapper, WorkLogMapper workLogMapper, TemplateMapper templateMapper,
                         RoomMapper roomMapper, PlayerMapper appPlayerMapper, AssetService assetService,
                         MembershipMapper membershipMapper, ObjectMapper objectMapper, AuditService auditService,
                         RankRewardService rankRewardService, BattleTableAssignmentService tableAssignments, JdbcTemplate jdbc) {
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
        this.tableAssignments = tableAssignments;
        this.jdbc = jdbc;
    }

    public Map<String, Object> page(Integer status, Long battleId, Long templateId, Long roomId, String playerSid,
                                    String createdFrom, String createdTo, int page, int pageSize) {
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        LocalDateTime from = parseDate(createdFrom, false), to = parseDate(createdTo, true);
        List<BattleVO> rows = battleMapper.page(TenantContext.tenantId(), TenantContext.storeId(), status, battleId,
                        templateId, roomId, blank(playerSid), from, to, (p - 1) * size, size)
                .stream().map(this::toVO).toList();
        return Map.of("rows", rows, "total", battleMapper.count(TenantContext.tenantId(), TenantContext.storeId(), status,
                battleId, templateId, roomId, blank(playerSid), from, to), "page", p, "pageSize", size);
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
                .stream().map(t -> new BattleTableVO(t.id, t.roomId, t.tableName, t.seatCount, t.closedAt)).toList();
        JsonNode snapshot = parse(battle.snapshotJson);
        JsonNode config = snapshot.path("config");
        List<BattlePlayerView> playerRows = playerMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), id);
        Map<Long, Long> balances = gameCardBalances(playerRows, config.path("gameCard").path("itemId").asLong(0));
        List<PlayerVO> players = playerRows.stream().map(p -> new PlayerVO(p.id, p.playerId, p.sid, p.name, p.phone, p.avatarUrl,
                p.tableId, p.seatNo, p.status, p.rebuyCount, p.rankNo, p.score, p.ticketStatus,
                p.chips == null ? 0 : p.chips, p.addOnCount == null ? 0 : p.addOnCount,
                balances.getOrDefault(p.playerId, 0L), pendingSeconds(p.status, p.seatedAt))).toList();
        List<Long> roomIds = new ArrayList<>();
        snapshot.path("roomIds").forEach(n -> roomIds.add(n.asLong()));
        RebuyOffer offer = battle.status == 2 && RebuySchedule.tiered(config) && config.path("gameCard").path("rebuyQty").asLong() > 0
                ? RebuySchedule.offer(config, clockService.state(id)) : null;
        return new BattleDetailVO(toVO(battle), tables, players, config, roomIds, battle.createdBy, offer);
    }

    public List<Map<String, Object>> movePlans(Long id) {
        BattleEntity battle = battleMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        return jdbc.queryForList("SELECT mp.id,mp.player_id AS playerId,p.sid,p.name,mp.from_table_id AS fromTableId," +
                        "src.table_name AS fromTableName,mp.from_seat_no AS fromSeatNo,mp.to_table_id AS toTableId," +
                        "dest.table_name AS toTableName,mp.status,mp.created_at AS createdAt,mp.completed_at AS completedAt " +
                        "FROM bt_mtt_move_plan mp JOIN as_player p ON p.id=mp.player_id " +
                        "JOIN bt_battle_table src ON src.id=mp.from_table_id JOIN bt_battle_table dest ON dest.id=mp.to_table_id " +
                        "WHERE mp.tenant_id=? AND mp.store_id=? AND mp.battle_id=? ORDER BY mp.id DESC LIMIT 100",
                TenantContext.tenantId(), TenantContext.storeId(), id);
    }

    @Transactional
    public List<Map<String, Object>> createMovePlan(Long id, MttMovePlanRequest request) {
        BattleEntity battle = lock(id);
        requireStatus(battle, 2, "只有进行中的 MTT 可安排迁座");
        requireMultiController(battle);
        List<BattleTableEntity> tables = tableMapper.listByBattle(battle.tenantId, battle.storeId, id);
        if (tables.size() < 2 || !"multi".equalsIgnoreCase(parse(battle.snapshotJson).path("config").path("tableMode").asText()))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "只有多桌比赛可安排拼桌");
        Map<Long, BattleTableEntity> byId = tables.stream().collect(Collectors.toMap(t -> t.id, t -> t));
        if (!byId.containsKey(request.sourceTableId()) || byId.get(request.sourceTableId()).closedAt != null)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "来源桌不属于本场比赛");
        Integer pending = jdbc.queryForObject("SELECT COUNT(*) FROM bt_mtt_move_plan WHERE tenant_id=? AND store_id=? " +
                        "AND battle_id=? AND status='PENDING'", Integer.class, battle.tenantId, battle.storeId, id);
        if (pending != null && pending > 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "上一轮拼桌仍有人未迁座，请先完成或处理上一轮计划");
        List<BattlePlayerView> seated = playerMapper.listByBattle(battle.tenantId, battle.storeId, id).stream()
                .filter(p -> Objects.equals(p.status, 1) && p.tableId != null).toList();
        List<BattlePlayerView> source = seated.stream().filter(p -> Objects.equals(p.tableId, request.sourceTableId())).toList();
        if (source.isEmpty() || request.targets() == null || request.targets().size() != source.size())
            throw new BusinessException(ErrorCode.BAD_REQUEST, "必须为来源桌每位在场玩家指定目标桌");
        Map<Long, BattlePlayerView> sourceByPlayer = source.stream().collect(Collectors.toMap(p -> p.playerId, p -> p));
        Map<Long, Integer> counts = new HashMap<>();
        for (BattlePlayerView p : seated) counts.merge(p.tableId, 1, Integer::sum);
        Set<Long> assigned = new HashSet<>();
        for (MttMoveTarget target : request.targets()) {
            if (target == null || target.playerId() == null || !assigned.add(target.playerId())
                    || !sourceByPlayer.containsKey(target.playerId()))
                throw new BusinessException(ErrorCode.BAD_REQUEST, "拼桌名单包含重复或非来源桌玩家");
            BattleTableEntity table = byId.get(target.tableId());
            if (table == null || table.closedAt != null || Objects.equals(table.id, request.sourceTableId()))
                throw new BusinessException(ErrorCode.BAD_REQUEST, "目标桌必须是本场其他牌桌");
            int count = counts.merge(table.id, 1, Integer::sum);
            if (count > table.seatCount)
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, table.tableName + "空座不足，无法容纳本次迁入玩家");
        }
        for (MttMoveTarget target : request.targets()) {
            BattlePlayerView p = sourceByPlayer.get(target.playerId());
            jdbc.update("INSERT INTO bt_mtt_move_plan(tenant_id,store_id,battle_id,player_id,from_table_id," +
                            "from_seat_no,to_table_id,status) VALUES(?,?,?,?,?,?,?,'PENDING')",
                    battle.tenantId, battle.storeId, id, p.playerId, request.sourceTableId(), p.seatNo, target.tableId());
            action(id, p.playerId, "MTT_MOVE_PLANNED", Map.of("fromTableId", request.sourceTableId(),
                    "fromSeatNo", p.seatNo, "toTableId", target.tableId()), null);
        }
        auditService.record("BATTLE_MTT_MOVE_PLAN", "BATTLE", id, 1,
                Map.of("sourceTableId", request.sourceTableId(), "playerCount", source.size()));
        return movePlans(id);
    }

    /** Close empty MTT tables after all players leave, but never close the last open table. */
    private void autoCloseEmptyMttTables(BattleEntity battle) {
        if (battle.status == null || battle.status != 2) return;
        if (!"multi".equalsIgnoreCase(parse(battle.snapshotJson).path("config").path("tableMode").asText())) return;
        List<BattleTableEntity> tables = tableMapper.listByBattle(battle.tenantId, battle.storeId, battle.id);
        long openCount = tables.stream().filter(t -> t.closedAt == null).count();
        if (openCount <= 1) return;
        for (BattleTableEntity table : tables) {
            if (table.closedAt != null) continue;
            Integer occupied = jdbc.queryForObject("SELECT COUNT(1) FROM bt_battle_player WHERE tenant_id=? AND store_id=? " +
                            "AND battle_id=? AND table_id=? AND status IN (1,5) AND deleted_at IS NULL",
                    Integer.class, battle.tenantId, battle.storeId, battle.id, table.id);
            if (occupied != null && occupied > 0) continue;
            Integer pending = jdbc.queryForObject("SELECT COUNT(1) FROM bt_mtt_move_plan WHERE tenant_id=? AND store_id=? " +
                            "AND battle_id=? AND from_table_id=? AND status='PENDING'",
                    Integer.class, battle.tenantId, battle.storeId, battle.id, table.id);
            if (pending != null && pending > 0) continue;
            jdbc.update("UPDATE bt_battle_table SET closed_at=NOW(3),closed_by=?,version=version+1 " +
                            "WHERE id=? AND tenant_id=? AND store_id=? AND battle_id=? AND closed_at IS NULL",
                    TenantContext.userId(), table.id, battle.tenantId, battle.storeId, battle.id);
            jdbc.update("UPDATE bt_dealer_table_assignment SET ended_at=NOW(3),ended_by=?,end_reason='MTT_TABLE_CLOSED' " +
                            "WHERE tenant_id=? AND store_id=? AND battle_id=? AND table_id=? AND ended_at IS NULL",
                    TenantContext.userId(), battle.tenantId, battle.storeId, battle.id, table.id);
            action(battle.id, null, "MTT_TABLE_CLOSED", Map.of("tableId", table.id, "auto", true), null);
            auditService.record("BATTLE_MTT_TABLE_CLOSED", "BATTLE", battle.id, 1,
                    Map.of("tableId", table.id, "auto", true));
            if (--openCount <= 1) break;
        }
    }

    @Transactional
    public BattleDetailVO closeMoveSource(Long id, Long sourceTableId) {
        BattleEntity battle = lock(id);
        requireStatus(battle, 2, "只有进行中的 MTT 可完成拼桌");
        requireMultiController(battle);
        BattleTableEntity source = tableMapper.lockOne(sourceTableId, battle.tenantId, battle.storeId, id);
        if (source == null) throw new BusinessException(ErrorCode.NOT_FOUND, "来源桌不属于本场比赛");
        if (source.closedAt != null) return detail(id);
        Integer plans = jdbc.queryForObject("SELECT COUNT(*) FROM bt_mtt_move_plan WHERE tenant_id=? AND store_id=? " +
                        "AND battle_id=? AND from_table_id=?", Integer.class,
                battle.tenantId, battle.storeId, id, sourceTableId);
        if (plans == null || plans == 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "这张桌尚无拼桌计划");
        Integer pending = jdbc.queryForObject("SELECT COUNT(*) FROM bt_mtt_move_plan WHERE tenant_id=? AND store_id=? " +
                        "AND battle_id=? AND from_table_id=? AND status='PENDING'", Integer.class,
                battle.tenantId, battle.storeId, id, sourceTableId);
        if (pending != null && pending > 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "仍有玩家未扫码到位，请先完成或处理迁座计划");
        Integer occupied = jdbc.queryForObject("SELECT COUNT(*) FROM bt_battle_player WHERE tenant_id=? AND store_id=? " +
                        "AND battle_id=? AND table_id=? AND status IN (1,5) AND deleted_at IS NULL", Integer.class,
                battle.tenantId, battle.storeId, id, sourceTableId);
        if (occupied != null && occupied > 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "来源桌仍有玩家，请先迁座或按现场规则处理");
        jdbc.update("UPDATE bt_battle_table SET closed_at=NOW(3),closed_by=?,version=version+1 " +
                        "WHERE id=? AND tenant_id=? AND store_id=? AND battle_id=? AND closed_at IS NULL",
                TenantContext.userId(), sourceTableId, battle.tenantId, battle.storeId, id);
        jdbc.update("UPDATE bt_dealer_table_assignment SET ended_at=NOW(3),ended_by=?,end_reason='MTT_TABLE_CLOSED' " +
                        "WHERE tenant_id=? AND store_id=? AND battle_id=? AND table_id=? AND ended_at IS NULL",
                TenantContext.userId(), battle.tenantId, battle.storeId, id, sourceTableId);
        action(id, null, "MTT_TABLE_CLOSED", Map.of("tableId", sourceTableId), null);
        auditService.record("BATTLE_MTT_TABLE_CLOSED", "BATTLE", id, 1, Map.of("tableId", sourceTableId));
        return detail(id);
    }

    @Transactional
    public List<Map<String, Object>> cancelMovePlan(Long id, Long planId, String reason) {
        BattleEntity battle = lock(id);
        requireStatus(battle, 2, "只有进行中的 MTT 可处理迁座计划");
        requireMultiController(battle);
        if (reason == null || reason.isBlank() || reason.length() > 200)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写 1–200 字取消原因");
        List<Map<String, Object>> plans = jdbc.queryForList("SELECT id,player_id,from_table_id FROM bt_mtt_move_plan " +
                        "WHERE id=? AND tenant_id=? AND store_id=? AND battle_id=? AND status='PENDING' FOR UPDATE",
                planId, battle.tenantId, battle.storeId, id);
        if (plans.size() != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该迁座计划已完成或不存在");
        jdbc.update("UPDATE bt_mtt_move_plan SET status='CANCELLED' WHERE id=? AND status='PENDING'", planId);
        long playerId = ((Number) plans.get(0).get("player_id")).longValue();
        action(id, playerId, "MTT_MOVE_CANCELLED", Map.of("planId", planId, "reason", reason.trim()), null);
        auditService.record("BATTLE_MTT_MOVE_CANCELLED", "BATTLE", id, 1,
                Map.of("planId", planId, "playerId", playerId, "reason", reason.trim()));
        return movePlans(id);
    }

    private Map<Long, Long> gameCardBalances(List<BattlePlayerView> players, long itemId) {
        if (itemId <= 0 || players.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(players.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(TenantContext.tenantId()); args.add(TenantContext.storeId()); args.add(itemId);
        players.forEach(p -> args.add(p.playerId));
        Map<Long, Long> result = new HashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT player_id,COALESCE(SUM(remaining),0) AS balance FROM as_item_batch " +
                        "WHERE tenant_id=? AND store_id=? AND item_id=? AND remaining>0 AND deleted_at IS NULL " +
                        "AND (expire_at IS NULL OR expire_at>NOW(3)) AND player_id IN (" + placeholders + ") GROUP BY player_id",
                args.toArray());
        for (Map<String, Object> row : rows) {
            result.put(((Number) row.get("player_id")).longValue(), ((Number) row.get("balance")).longValue());
        }
        return result;
    }

    private Long pendingSeconds(Integer status, LocalDateTime seatedAt) {
        if (!Objects.equals(status, 5) || seatedAt == null) return null;
        return Math.max(0, Duration.between(LocalDateTime.now(), seatedAt.plusSeconds(PendingSeatExpiryService.HOLD_SECONDS)).toSeconds());
    }

    private boolean pendingExpired(BattlePlayerEntity player) {
        return Objects.equals(player.status, 5) && player.seatedAt != null
                && !LocalDateTime.now().isBefore(player.seatedAt.plusSeconds(PendingSeatExpiryService.HOLD_SECONDS));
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
        if (("MULTI".equalsIgnoreCase(template.tableMode) || "MTT".equalsIgnoreCase(template.battleType))
                && !isManagerOrOwner()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "多桌比赛只能由店长或老板创建");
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
        snapshot.set("config", BattleTemplateService.withSeatDefault(parse(template.configJson)));
        ObjectNode giftPrizes = snapshot.putObject("giftPrizes");
        for (JsonNode row : snapshot.path("config").path("rewardsByRank")) {
            if (!row.hasNonNull("giftId")) continue;
            long giftId = row.path("giftId").asLong();
            var gifts = jdbc.queryForList("SELECT name,choice_json AS rule FROM mk_gift WHERE tenant_id=? AND store_id=? AND id=? AND status=1 AND deleted_at IS NULL AND choice_json IS NOT NULL",
                    TenantContext.tenantId(), TenantContext.storeId(), giftId);
            if (gifts.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST,"名次礼包已停用或不存在，请更新比赛模板");
            ObjectNode prize = (ObjectNode)parse(gifts.get(0).get("rule").toString());
            prize.put("giftId",giftId).put("name",gifts.get(0).get("name").toString()).put("battleName",req.name());
            giftPrizes.set(row.path("rank").asText(),prize);
        }
        if (req.rebuyLimit() != null && !RebuySchedule.tiered(snapshot.path("config"))) {
            if (req.rebuyLimit() < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "Rebuy 上限不能小于 0");
            if (!(snapshot.path("config") instanceof ObjectNode config)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛模板配置不可用");
            }
            config.put("rebuyLimit", req.rebuyLimit());
            if (config.path("liveEventRules").isObject()) {
                ((ObjectNode) config.path("liveEventRules")).put("rebuyLimit", req.rebuyLimit());
            }
        }
        ArrayNode roomIds = snapshot.putArray("roomIds");
        rooms.forEach(r -> roomIds.add(r.id));
        snapshot.put("templateName", template.name);
        BattleEntity battle = new BattleEntity();
        battle.tenantId = TenantContext.tenantId(); battle.storeId = TenantContext.storeId();
        battle.templateId = template.id; battle.templateVersion = template.templateVersion;
        battle.name = req.name(); battle.status = 0;
        battle.roomName = rooms.stream().map(r -> r.name).collect(Collectors.joining(" / "));
        battle.openTime = req.openTime();
        battle.createdBy = TenantContext.userId();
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
        requireMultiController(battle);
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
        requireMultiController(battle);
        requireStatus(battle, 1, "只有开放落座中的比赛可开局");
        int pendingCard = playerMapper.countPendingCard(TenantContext.tenantId(), TenantContext.storeId(), id);
        if (pendingCard > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR,
                    "仍有 " + pendingCard + " 名橙色就绪玩家未消耗游戏卡，需完成游戏卡报名后才能开局");
        }
        if (playerMapper.countSeated(TenantContext.tenantId(), TenantContext.storeId(), id) < 2) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "至少 2 人落座才能开局");
        }
        battle.status = 2; battle.startTime = LocalDateTime.now();
        battleMapper.updateById(battle);
        workLog(battle);
        action(id, null, "START", Map.of(), null);
        return detail(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BattleDetailVO join(Long id, JoinRequest req) {
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), req.sid());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return joinPlayer(id, player, false);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void joinCustomer(Long id) {
        PlayerEntity player = appPlayerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家资产尚未开通");
        joinPlayer(id, player, true);
    }

    public record LateOffer(long dropId, long cards, long chips) {}

    public LateOffer lateOffer(Long id, Long tableId, Integer seatNo) {
        BattleEntity battle = battleMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        return lateOffer(battle, tableId, seatNo);
    }

    private LateOffer lateOffer(BattleEntity battle, Long tableId, Integer seatNo) {
        requireStatus(battle, 2, "比赛已变化，请刷新");
        JsonNode config = parse(battle.snapshotJson).path("config");
        JsonNode rules = config.path("liveEventRules");
        JsonNode card = config.path("gameCard");
        long qty = card.path("rebuyQty").asLong();
        if (!rules.path("allowLateSeat").booleanValue() || qty <= 0 || card.path("itemId").asLong() <= 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "本场未开放中途补位");
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId();
        if (playerMapper.countSeated(tenant, store, battle.id) < 2)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛已进入结算阶段");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM bt_mtt_move_plan WHERE tenant_id=? AND store_id=? AND battle_id=? AND status='PENDING'",
                Integer.class, tenant, store, battle.id) > 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "拼桌中，暂不可补位");
        // A stale confirmation cannot claim a later vacancy at the same seat.
        List<Long> drops = jdbc.queryForList("SELECT IF(action_type='DROP',id,0) FROM bt_battle_action " +
                "WHERE tenant_id=? AND store_id=? AND battle_id=? AND deleted_at IS NULL AND action_type IN ('DROP','LATE_JOIN') " +
                "AND JSON_EXTRACT(payload_json,'$.tableId')=? AND JSON_EXTRACT(payload_json,'$.seatNo')=? ORDER BY id DESC LIMIT 1",
                Long.class, tenant, store, battle.id, tableId, seatNo);
        if (drops.isEmpty() || drops.get(0) <= 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "仅可补入荷官已确认掉落的空座");
        long chips = rebuyChips(battle, config);
        if (chips <= 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前未开放 Rebuy");
        return new LateOffer(drops.get(0), qty, chips);
    }

    private long rebuyChips(BattleEntity battle, JsonNode config) {
        if (RebuySchedule.tiered(config)) {
            long chips = RebuySchedule.offer(config, clockService.state(battle.id)).chips();
            if (chips <= 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前盲注阶段未开放 Rebuy");
            return chips;
        }
        JsonNode rules = config.path("liveEventRules");
        int level = rules.path("rebuyCutoffLevel").asInt();
        if (level > 0) clockService.requireBeforeCutoff(battle.id, level);
        else requireEventCutoff(battle, rules.path("rebuyCutoffMinutes").asInt());
        return config.path("chipConfig").path("rebuyChips").asLong();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void lateJoin(Long id, Long roomId, Long tableId, Integer seatNo, LateOffer expected) {
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId();
        BattleEntity battle = lock(id);
        requireStatus(battle, 2, "只有进行中的比赛可以补位");
        PlayerEntity player = appPlayerMapper.findByCustomer(tenant, store, TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家资产尚未开通");
        jdbc.queryForList("SELECT id FROM as_player WHERE id=? AND tenant_id=? AND store_id=? FOR UPDATE",
                player.id, tenant, store);
        BattleTableEntity table = tableMapper.lockOne(tableId, tenant, store, id);
        if (table == null || table.closedAt != null || roomId == null || !roomId.equals(table.roomId)
                || seatNo == null || seatNo < 1 || seatNo > table.seatCount)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "补位桌号或座位无效");
        BattlePlayerEntity existing = playerMapper.lock(tenant, store, id, player.id);
        if (existing != null) {
            if (Objects.equals(existing.status, 1) && tableId.equals(existing.tableId) && seatNo.equals(existing.seatNo)) return;
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "本场已有参赛记录，不能再次补位");
        }
        if (!playerMapper.lockActiveSeatedByPlayer(tenant, store, player.id).isEmpty())
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "请先处理已占用的座位");
        if (!playerMapper.lockOccupiedSeat(tenant, store, id, tableId, seatNo).isEmpty())
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "座位已占用");
        LateOffer offer = lateOffer(battle, tableId, seatNo);
        if (!offer.equals(expected)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "座位或发码已变化，请重新选座确认");
        long itemId = parse(battle.snapshotJson).path("config").path("gameCard").path("itemId").asLong();
        assetService.consumeItemForBiz(tenant, store, player.id, itemId, offer.cards(), "BATTLE_JOIN", "BATTLE-" + id,
                "battle:" + id + ":join:" + player.id, "中途补位扣游戏卡");
        BattlePlayerEntity bp = new BattlePlayerEntity();
        bp.tenantId = tenant; bp.storeId = store; bp.battleId = id; bp.playerId = player.id;
        bp.tableId = tableId; bp.seatNo = seatNo; bp.status = 1; bp.ticketStatus = "PAID";
        bp.chips = offer.chips(); bp.rebuyCount = 0; bp.addOnCount = 0; bp.score = 0; bp.version = 1;
        bp.joinedAt = bp.seatedAt = LocalDateTime.now();
        playerMapper.insert(bp);
        Map<String, Object> payload = Map.of("playerId", player.id, "tableId", tableId, "seatNo", seatNo,
                "dropId", offer.dropId(), "cards", offer.cards(), "chips", offer.chips());
        action(id, player.id, "LATE_JOIN", payload, null);
        auditService.record("BATTLE_LATE_JOIN", "BATTLE", id, 1, payload);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reserveCustomerSeat(Long id, SeatRequest req, Long roomId) {
        BattleEntity battle = lock(id);
        if (battle.status == 2) {
            moveCustomerSeat(battle, req, roomId);
            return;
        }
        requireStatus(battle, 1, "只有开放落座中的比赛可扫码占座");
        PlayerEntity player = appPlayerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家资产尚未开通");
        jdbc.queryForList("SELECT id FROM as_player WHERE id=? AND tenant_id=? AND store_id=? FOR UPDATE",
                player.id, TenantContext.tenantId(), TenantContext.storeId());
        BattleTableEntity table = tableMapper.lockOne(req.tableId(), TenantContext.tenantId(), TenantContext.storeId(), id);
        if (table == null || !Objects.equals(table.roomId, roomId))
            throw new BusinessException(ErrorCode.NOT_FOUND, "二维码对应的牌桌不属于本场比赛");
        if (req.seatNo() == null || req.seatNo() < 1 || req.seatNo() > table.seatCount)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "座位号越界");
        BattlePlayerEntity existing = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        List<BattlePlayerEntity> activeSeats = playerMapper.lockActiveSeatedByPlayer(
                TenantContext.tenantId(), TenantContext.storeId(), player.id);
        for (BattlePlayerEntity seat : activeSeats) {
            if (Objects.equals(seat.status, 1) && (!Objects.equals(seat.battleId, id)
                    || !Objects.equals(seat.tableId, table.id) || !Objects.equals(seat.seatNo, req.seatNo()))) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "你正在其他座位游戏中，不能更换座位");
            }
        }
        if (existing != null) {
            if ((existing.status == 5 || existing.status == 1) && Objects.equals(existing.tableId, req.tableId())
                    && Objects.equals(existing.seatNo, req.seatNo())) {
                if (pendingExpired(existing))
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR, "座位保留已超时，请刷新后重新扫码");
                return;
            }
            if (existing.status != 4 && existing.status != 5
                    && !(existing.status == 0 && existing.tableId == null))
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前参赛状态不可换座");
        }
        if (!playerMapper.lockOccupiedSeat(TenantContext.tenantId(), TenantContext.storeId(), id, table.id, req.seatNo()).isEmpty())
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "座位已占用");
        JsonNode card = parse(battle.snapshotJson).path("config").path("gameCard");
        if (!card.isObject() || card.path("itemId").asLong(0) <= 0 || card.path("entryQty").asInt(0) <= 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "本场未配置游戏卡报名");
        int capacity = tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), id).stream()
                .mapToInt(t -> t.seatCount).sum();
        if (capacity > 0 && (existing == null || Objects.equals(existing.status, 4))
                && playerMapper.countActiveByBattle(TenantContext.tenantId(), TenantContext.storeId(), id) >= capacity)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛名额已满");
        for (BattlePlayerEntity seat : activeSeats) {
            if (!Objects.equals(seat.status, 5) || Objects.equals(seat.battleId, id)) continue;
            if (playerMapper.releasePendingSeatForMove(seat.id, TenantContext.tenantId(), TenantContext.storeId()) != 1)
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "原待付座位已变化，请刷新后重试");
            action(seat.battleId, player.id, "SEAT_MOVED_OUT",
                    Map.of("tableId", seat.tableId, "seatNo", seat.seatNo, "toBattleId", id), null);
        }
        if (existing != null && existing.status == 0 && existing.tableId == null) {
            seatPlayer(id, player, req, true, roomId);
            return;
        }
        BattlePlayerEntity pending = existing != null ? existing : new BattlePlayerEntity();
        pending.tenantId = battle.tenantId; pending.storeId = battle.storeId; pending.battleId = id;
        pending.playerId = player.id; pending.tableId = table.id; pending.seatNo = req.seatNo();
        pending.status = 5; pending.ticketStatus = "UNPAID"; pending.chips = 0L;
        pending.rebuyCount = 0; pending.addOnCount = 0; pending.score = 0;
        pending.seatedAt = LocalDateTime.now();
        if (existing == null) pending.version = 1;
        if (existing == null) playerMapper.insert(pending); else playerMapper.updateById(pending);
        action(id, player.id, "SEAT_PENDING", Map.of("tableId", table.id, "seatNo", req.seatNo()), null);
        auditService.record("BATTLE_SEAT_PENDING", "BATTLE", id, 1,
                Map.of("playerId", player.id, "tableId", table.id, "seatNo", req.seatNo()));
    }

    /** A running MTT move is completed only when the player scans a vacant seat on the planned table. */
    private void moveCustomerSeat(BattleEntity battle, SeatRequest req, Long roomId) {
        if (!"multi".equalsIgnoreCase(parse(battle.snapshotJson).path("config").path("tableMode").asText()))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "进行中的单桌比赛不可扫码换座");
        PlayerEntity player = appPlayerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家资产尚未开通");
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), battle.id, player.id);
        if (bp == null || !Objects.equals(bp.status, 1) || bp.tableId == null)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "只有本场正在游戏中的玩家可迁座");
        BattleTableEntity target = tableMapper.lockOne(req.tableId(), TenantContext.tenantId(), TenantContext.storeId(), battle.id);
        if (target == null || target.closedAt != null || !Objects.equals(target.roomId, roomId))
            throw new BusinessException(ErrorCode.NOT_FOUND, "目标牌桌不属于本场比赛");
        if (req.seatNo() == null || req.seatNo() < 1 || req.seatNo() > target.seatCount)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "座位号越界");
        if (Objects.equals(bp.tableId, target.id) && Objects.equals(bp.seatNo, req.seatNo())) return;
        List<Map<String, Object>> plans = jdbc.queryForList("SELECT id,from_table_id,from_seat_no,to_table_id,status " +
                        "FROM bt_mtt_move_plan WHERE tenant_id=? AND store_id=? AND battle_id=? AND player_id=? " +
                        "AND status='PENDING' ORDER BY id DESC LIMIT 1 FOR UPDATE",
                TenantContext.tenantId(), TenantContext.storeId(), battle.id, player.id);
        if (plans.size() != 1 || !"PENDING".equals(plans.get(0).get("status")))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "店长尚未安排迁座，请先确认目标牌桌");
        Map<String, Object> plan = plans.get(0);
        long sourceTableId = ((Number) plan.get("from_table_id")).longValue();
        int sourceSeatNo = ((Number) plan.get("from_seat_no")).intValue();
        if (!Objects.equals(bp.tableId, sourceTableId) || !Objects.equals(bp.seatNo, sourceSeatNo)
                || !Objects.equals(target.id, ((Number) plan.get("to_table_id")).longValue()))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "迁座计划与当前座位或目标牌桌不一致");
        if (!playerMapper.lockOccupiedSeat(TenantContext.tenantId(), TenantContext.storeId(), battle.id,
                target.id, req.seatNo()).isEmpty())
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "目标座位已占用，请扫描同桌其他空座");
        bp.tableId = target.id;
        bp.seatNo = req.seatNo();
        bp.seatedAt = LocalDateTime.now();
        playerMapper.updateById(bp);
        jdbc.update("UPDATE bt_mtt_move_plan SET status='COMPLETED',completed_at=NOW(3) WHERE id=? AND status='PENDING'",
                plan.get("id"));
        action(battle.id, player.id, "MTT_MOVE", Map.of("fromTableId", sourceTableId,
                "fromSeatNo", sourceSeatNo, "toTableId", target.id, "toSeatNo", req.seatNo()), null);
        auditService.record("BATTLE_MTT_MOVE", "BATTLE", battle.id, 1, Map.of("playerId", player.id,
                "fromTableId", sourceTableId, "toTableId", target.id, "toSeatNo", req.seatNo()));
        autoCloseEmptyMttTables(battle);
    }

    private BattleDetailVO joinPlayer(Long id, PlayerEntity player, boolean selfService) {
        BattleEntity battle = lock(id);
        if (battle.status != 0 && battle.status != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前状态不可报名");
        BattlePlayerEntity existing = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (existing != null && (existing.status == null || existing.status != 5 || !selfService)) return detail(id);
        if (existing != null && pendingExpired(existing))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "座位保留已超时，请刷新后重新扫码");
        if (selfService && battle.status == 0 && battle.openTime != null && LocalDateTime.now().isBefore(battle.openTime))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "报名尚未开放");

        int capacity = tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), id).stream()
                .mapToInt(t -> t.seatCount).sum();
        if (existing == null && capacity > 0 && playerMapper.countActiveByBattle(TenantContext.tenantId(), TenantContext.storeId(), id) >= capacity) {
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
        if (existing != null) {
            existing.status = 1; existing.ticketStatus = ticketStatus;
            existing.chips = initialChips(battle, config); existing.joinedAt = LocalDateTime.now();
            playerMapper.updateById(existing);
            action(id, player.id, "JOIN", Map.of("sid", player.sid, "ticketStatus", ticketStatus), null);
            auditService.record("BATTLE_JOIN", "BATTLE", id, 1,
                    Map.of("playerId", player.id, "ticketStatus", ticketStatus));
            return detail(id);
        }
        BattlePlayerEntity bp = new BattlePlayerEntity();
        bp.tenantId = battle.tenantId; bp.storeId = battle.storeId; bp.battleId = id;
        bp.playerId = player.id; bp.status = 0; bp.chips = initialChips(battle, config);
        bp.rebuyCount = 0; bp.addOnCount = 0; bp.rankNo = null; bp.score = 0;
        bp.ticketStatus = ticketStatus; bp.joinedAt = LocalDateTime.now(); bp.version = 1;
        playerMapper.insert(bp);
        action(id, player.id, "JOIN", Map.of("sid", player.sid, "ticketStatus", ticketStatus), null);
        auditService.record("BATTLE_JOIN", "BATTLE", id, 1, Map.of("playerId", player.id, "ticketStatus", ticketStatus));
        return detail(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BattleDetailVO seat(Long id, String sid, SeatRequest req) {
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return seatPlayer(id, player, req, false);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void seatCustomer(Long id, SeatRequest req, Long roomId) {
        lock(id);
        PlayerEntity player = appPlayerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家资产尚未开通");
        jdbc.queryForList("SELECT id FROM as_player WHERE id=? AND tenant_id=? AND store_id=? FOR UPDATE",
                player.id, TenantContext.tenantId(), TenantContext.storeId());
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
        BattleTableEntity table = tableMapper.lockOne(req.tableId(), TenantContext.tenantId(), TenantContext.storeId(), id);
        if (table == null || (selfService && !Objects.equals(table.roomId, roomId)))
            throw new BusinessException(ErrorCode.NOT_FOUND, "二维码对应的牌桌不属于本场比赛");
        if (req.seatNo() < 1 || req.seatNo() > table.seatCount) throw new BusinessException(ErrorCode.BAD_REQUEST, "座位号越界");
        if (selfService) {
            for (BattlePlayerEntity seat : playerMapper.lockActiveSeatedByPlayer(
                    TenantContext.tenantId(), TenantContext.storeId(), player.id)) {
                if (!Objects.equals(seat.battleId, id) || !Objects.equals(seat.tableId, table.id)
                        || !Objects.equals(seat.seatNo, req.seatNo()))
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR, "你已有其他比赛座位，请先完成当前比赛");
            }
        }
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
    public BattleDetailVO zeroChips(Long id, String sid, Long tableId, String idemKey) {
        return playerEvent(id, sid, tableId, "CHIPS_ZERO", null, idemKey);
    }

    @Transactional
    public BattleDetailVO rebuy(Long id, String sid, Long tableId, Long expectedChips, String idemKey) {
        return playerEvent(id, sid, tableId, "REBUY", expectedChips, idemKey);
    }

    @Transactional
    public BattleDetailVO addOn(Long id, String sid, Long tableId, String idemKey) {
        return playerEvent(id, sid, tableId, "ADD_ON", null, idemKey);
    }

    private BattleDetailVO playerEvent(Long id, String sid, Long tableId, String type, Long expectedChips, String idemKey) {
        if (tableId == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择玩家原牌桌");
        requireIdemKey(idemKey);
        BattleEntity battle = lock(id);
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        BattleActionEntity previous = actionMapper.findByIdem(idemKey);
        if (previous != null) return replayPlayerEvent(previous, id, player.id, type);
        requireStatus(battle, 2, "只有进行中的比赛可执行玩家现场操作");
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (bp == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家未报名");
        requireSeated(bp);
        long assignmentId = tableAssignments.requireLiveTableAccess(id, bp.tableId, bp.playerId, type);
        requireOriginalSeat(bp, tableId);

        if ("CHIPS_ZERO".equals(type)) {
            if (chips(bp) == 0) return detail(id);
            long before = chips(bp);
            bp.chips = 0L;
            playerMapper.updateById(bp);
            action(id, player.id, type, Map.of("tableId", bp.tableId, "seatNo", bp.seatNo,
                    "chipsBefore", before, "chipsAfter", 0, "assignmentId", assignmentId), idemKey);
            auditService.record("BATTLE_CHIPS_ZERO", "BATTLE", id, 1,
                    Map.of("playerId", player.id, "tableId", bp.tableId, "seatNo", bp.seatNo, "assignmentId", assignmentId));
            return detail(id);
        }

        JsonNode config = parse(battle.snapshotJson).path("config");
        JsonNode card = config.path("gameCard");
        String qtyField = "REBUY".equals(type) ? "rebuyQty" : "addOnQty";
        String chipsField = "REBUY".equals(type) ? "rebuyChips" : "addOnChips";
        String limitField = "REBUY".equals(type) ? "rebuyLimit" : "addOnLimit";
        String cutoffField = "REBUY".equals(type) ? "rebuyCutoffMinutes" : "addOnCutoffMinutes";
        long itemId = card.path("itemId").asLong(0);
        long qty = card.path(qtyField).asLong(0);
        boolean tieredRebuy = "REBUY".equals(type) && RebuySchedule.tiered(config);
        long issuedChips = config.path("chipConfig").path(chipsField).asLong(0);
        if (!card.isObject() || itemId <= 0 || qty <= 0 || (!tieredRebuy && issuedChips <= 0)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "本场未启用该游戏卡现场事件或配置不完整");
        }
        if ("REBUY".equals(type) && chips(bp) != 0) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "请先现场核实并记录玩家筹码归零");
        }
        int count = "REBUY".equals(type) ? (bp.rebuyCount == null ? 0 : bp.rebuyCount) : (bp.addOnCount == null ? 0 : bp.addOnCount);
        int limit = config.path("liveEventRules").path(limitField).asInt(0);
        if (limit > 0 && count >= limit) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该现场事件次数已达本场上限");
        String cutoffLevelField = "REBUY".equals(type) ? "rebuyCutoffLevel" : "addOnCutoffLevel";
        int cutoffLevel = config.path("liveEventRules").path(cutoffLevelField).asInt(0);
        if ("REBUY".equals(type)) {
            issuedChips = rebuyChips(battle, config);
            if (tieredRebuy && !Objects.equals(expectedChips, issuedChips))
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Rebuy 发码已更新，请刷新并重新确认");
        } else if (cutoffLevel > 0) {
            clockService.requireBeforeCutoff(id, cutoffLevel);
        } else {
            requireEventCutoff(battle, config.path("liveEventRules").path(cutoffField).asInt(0));
        }

        int nextCount = count + 1;
        String bizType = "REBUY".equals(type) ? "BATTLE_REBUY" : "BATTLE_ADD_ON";
        String eventKey = "battle:" + id + ":" + type.toLowerCase(Locale.ROOT) + ":" + player.id + ":" + nextCount;
        assetService.consumeItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                itemId, qty, bizType, "BATTLE-" + id, eventKey,
                "REBUY".equals(type) ? "比赛 Rebuy 扣游戏卡" : "比赛 Add-on 扣游戏卡");
        long before = chips(bp);
        long after;
        try { after = "REBUY".equals(type) ? issuedChips : Math.addExact(before, issuedChips); }
        catch (ArithmeticException e) { throw new BusinessException(ErrorCode.BUSINESS_ERROR, "筹码数量超出可记录范围"); }
        bp.chips = after;
        if ("REBUY".equals(type)) bp.rebuyCount = nextCount; else bp.addOnCount = nextCount;
        playerMapper.updateById(bp);
        action(id, player.id, type, Map.of("tableId", bp.tableId, "seatNo", bp.seatNo,
                "cardItemId", itemId, "cardQty", qty, "chipsBefore", before,
                "chipsAdded", issuedChips, "chipsAfter", after, "count", nextCount, "assignmentId", assignmentId), idemKey);
        auditService.record(bizType, "BATTLE", id, 1, Map.of("playerId", player.id, "tableId", bp.tableId,
                "cardItemId", itemId, "cardQty", qty, "chipsAfter", after, "count", nextCount, "assignmentId", assignmentId));
        return detail(id);
    }

    private void requireOriginalSeat(BattlePlayerEntity bp, Long tableId) {
        if (bp.tableId == null || bp.seatNo == null || !Objects.equals(bp.tableId, tableId)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家不在所操作牌桌，请刷新原座信息");
        }
    }

    private void requireEventCutoff(BattleEntity battle, int cutoffMinutes) {
        if (cutoffMinutes <= 0) return;
        if (battle.startTime == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "本场缺少实际开局时间，无法校验截止");
        if (LocalDateTime.now().isAfter(battle.startTime.plusMinutes(cutoffMinutes))) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该现场事件已超过本场截止时间");
        }
    }

    private BattleDetailVO priorPlayerEvent(BattleActionEntity previous, Long battleId, Long playerId, String type) {
        if (!Objects.equals(previous.tenantId, TenantContext.tenantId()) || !Objects.equals(previous.storeId, TenantContext.storeId())
                || !Objects.equals(previous.battleId, battleId) || !Objects.equals(previous.playerId, playerId)
                || !Objects.equals(previous.actionType, type)) {
            throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已被其他玩家或操作使用");
        }
        return detail(battleId);
    }

    /** 幂等重放只免除重复写入，不免除当前桌权；换班后旧荷官不能拿旧键获得成功结果。 */
    private BattleDetailVO replayPlayerEvent(BattleActionEntity previous, Long battleId, Long playerId, String type) {
        BattleDetailVO result = priorPlayerEvent(previous, battleId, playerId, type);
        long originalTableId = parse(previous.payloadJson).path("tableId").asLong(0);
        if (originalTableId > 0) {
            tableAssignments.requireLiveTableAccess(battleId, originalTableId, playerId, type);
        }
        return result;
    }

    private long chips(BattlePlayerEntity bp) { return bp.chips == null ? 0 : bp.chips; }

    private long initialChips(BattleEntity battle, BattleConfig legacy) {
        JsonNode config = parse(battle.snapshotJson).path("config");
        if (config.path("gameCard").isObject()) {
            long initial = config.path("chipConfig").path("initial").asLong(0);
            if (initial <= 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛初始筹码配置无效");
            return initial;
        }
        return legacy.startingChips() == null ? 0 : Math.max(0, legacy.startingChips());
    }

    @Transactional
    public BattleDetailVO cancelPendingSeat(Long id, String sid, Long tableId, String idemKey) {
        if (tableId == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "请确认玩家所在牌桌");
        requireIdemKey(idemKey);
        BattleEntity battle = lock(id);
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        BattleActionEntity previous = actionMapper.findByIdem(idemKey);
        if (previous != null) return replayPlayerEvent(previous, id, player.id, "SEAT_CANCEL");
        requireStatus(battle, 1, "只有开放落座中的比赛可取消待付座位");
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (bp == null || !Objects.equals(bp.status, 5))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家当前没有待付座位");
        requireOriginalSeat(bp, tableId);
        long assignmentId = tableAssignments.requireLiveTableAccess(id, bp.tableId, bp.playerId, "SEAT_CANCEL");
        Map<String, Object> context = Map.of("playerId", bp.playerId, "tableId", bp.tableId,
                "seatNo", bp.seatNo, "assignmentId", assignmentId);
        if (playerMapper.cancelPendingSeatByDealer(TenantContext.tenantId(), TenantContext.storeId(), id, bp.playerId) != 1)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "待付座位状态已变化，请刷新后重试");
        action(id, bp.playerId, "SEAT_CANCEL", context, idemKey);
        auditService.record("BATTLE_SEAT_CANCEL", "BATTLE", id, 1, context);
        return detail(id);
    }

    @Transactional
    public BattleDetailVO drop(Long id, String sid, Long tableId, String reason, String idemKey) {
        if (tableId == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "掉落必须确认玩家原牌桌");
        BattleEntity battle = lock(id);
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        if (idemKey != null && !idemKey.isBlank()) {
            BattleActionEntity previous = actionMapper.findByIdem(idemKey);
            if (previous != null) return replayPlayerEvent(previous, id, player.id, "DROP");
        }
        requireStatus(battle, 2, "只有进行中的比赛可掉落");
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (bp == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家未报名");
        requireSeated(bp);
        long assignmentId = tableAssignments.requireLiveTableAccess(id, bp.tableId, bp.playerId, "DROP");
        requireOriginalSeat(bp, tableId);
        playerMapper.clearSeat(TenantContext.tenantId(), TenantContext.storeId(), id, bp.playerId, 2);
        String actionReason = reason == null || reason.isBlank() ? "荷官现场掉落" : reason.trim();
        action(id, bp.playerId, "DROP", Map.of("reason", actionReason, "tableId", bp.tableId,
                "seatNo", bp.seatNo, "assignmentId", assignmentId), idemKey);
        auditService.record("BATTLE_DROP", "BATTLE", id, 1, Map.of("playerId", bp.playerId, "tableId", bp.tableId,
                "seatNo", bp.seatNo, "assignmentId", assignmentId, "reason", actionReason));
        autoCloseEmptyMttTables(battle);
        return detail(id);
    }

    @Transactional
    public BattleDetailVO withdraw(Long id, String sid, Long tableId, String reason, String idemKey) {
        BattleEntity battle = lock(id);
        if (battle.status != 1 && battle.status != 2) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "当前状态不可退赛");
        PlayerEntity player = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        if (idemKey != null && !idemKey.isBlank()) {
            BattleActionEntity previous = actionMapper.findByIdem(idemKey);
            if (previous != null) return replayPlayerEvent(previous, id, player.id, "WITHDRAW");
        }
        BattlePlayerEntity bp = playerMapper.lock(TenantContext.tenantId(), TenantContext.storeId(), id, player.id);
        if (bp == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "玩家未报名");
        if (bp.status == 3 || bp.status == 4) return detail(id);

        Map<String, Object> payload = new LinkedHashMap<>();
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put("playerId", bp.playerId);
        if (bp.status != null && bp.status == 1) {
            if (tableId == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "已落座玩家退赛必须确认玩家原牌桌");
            long assignmentId = tableAssignments.requireLiveTableAccess(id, bp.tableId, bp.playerId, "WITHDRAW");
            requireOriginalSeat(bp, tableId);
            payload.put("tableId", bp.tableId);
            payload.put("seatNo", bp.seatNo);
            payload.put("assignmentId", assignmentId);
            audit.put("tableId", bp.tableId);
            audit.put("seatNo", bp.seatNo);
            audit.put("assignmentId", assignmentId);
        }
        String actionReason = reason == null || reason.isBlank() ? "荷官现场退赛" : reason.trim();
        payload.put("reason", actionReason);
        audit.put("reason", actionReason);
        playerMapper.clearSeat(TenantContext.tenantId(), TenantContext.storeId(), id, bp.playerId, 3);
        action(id, bp.playerId, "WITHDRAW", payload, idemKey);
        auditService.record("BATTLE_WITHDRAW", "BATTLE", id, 1, audit);
        autoCloseEmptyMttTables(battle);
        return detail(id);
    }

    public SingleTableSettlementPreview previewSingleTableSettlement(Long id) {
        BattleEntity battle = battleMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        return singleTableSettlement(battle);
    }

    public SingleTableSettlementPreview previewMttSettlement(Long id) {
        BattleEntity battle = battleMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        requireMultiController(battle);
        return mttSettlement(battle);
    }

    @Transactional
    public BattleDetailVO settleMttAuto(Long id, String idemKey) {
        requireIdemKey(idemKey);
        BattleEntity battle = lock(id);
        requireMultiController(battle);
        BattleActionEntity previous = actionMapper.findByIdem(idemKey);
        if (previous != null) {
            if (!Objects.equals(previous.tenantId, TenantContext.tenantId())
                    || !Objects.equals(previous.storeId, TenantContext.storeId())
                    || !Objects.equals(previous.battleId, id) || !"SETTLE".equals(previous.actionType)
                    || !parse(previous.payloadJson).path("auto").asBoolean(false))
                throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已被其他操作使用");
            return detail(id);
        }
        SingleTableSettlementPreview preview = mttSettlement(battle);
        SettlementRequest req = new SettlementRequest(preview.players().stream()
                .map(row -> new RankInput(row.sid(), row.rank(), row.score())).toList());
        return settleValidated(id, battle, req, idemKey, true);
    }

    private SingleTableSettlementPreview mttSettlement(BattleEntity battle) {
        requireStatus(battle, 2, "只有进行中的比赛可结算");
        if (tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), battle.id).size() < 2
                || !"multi".equalsIgnoreCase(parse(battle.snapshotJson).path("config").path("tableMode").asText()))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "此操作只适用于多桌比赛");
        Integer pending = jdbc.queryForObject("SELECT COUNT(*) FROM bt_mtt_move_plan WHERE tenant_id=? AND store_id=? " +
                        "AND battle_id=? AND status='PENDING'", Integer.class,
                TenantContext.tenantId(), TenantContext.storeId(), battle.id);
        if (pending != null && pending > 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "仍有未完成的迁座计划，请先处理");
        return automaticSettlement(battle);
    }

    @Transactional
    public BattleDetailVO settleSingleTable(Long id, String idemKey) {
        requireIdemKey(idemKey);
        BattleActionEntity previous = actionMapper.findByIdem(idemKey);
        if (previous != null) {
            if (!Objects.equals(previous.tenantId, TenantContext.tenantId())
                    || !Objects.equals(previous.storeId, TenantContext.storeId())
                    || !Objects.equals(previous.battleId, id) || !"SETTLE".equals(previous.actionType)
                    || !parse(previous.payloadJson).path("auto").asBoolean(false))
                throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已被其他操作使用");
            return detail(id);
        }
        BattleEntity battle = lock(id);
        SingleTableSettlementPreview preview = singleTableSettlement(battle);
        SettlementRequest req = new SettlementRequest(preview.players().stream()
                .map(row -> new RankInput(row.sid(), row.rank(), row.score())).toList());
        return settleValidated(id, battle, req, idemKey, true);
    }

    private SingleTableSettlementPreview singleTableSettlement(BattleEntity battle) {
        requireStatus(battle, 2, "只有进行中的比赛可结算");
        if (tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), battle.id).size() != 1)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "自动排名仅支持单桌比赛");
        return automaticSettlement(battle);
    }

    private SingleTableSettlementPreview automaticSettlement(BattleEntity battle) {
        List<BattlePlayerView> players = playerMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), battle.id);
        List<BattlePlayerView> live = players.stream().filter(p -> Objects.equals(p.status, 1)).toList();
        List<BattlePlayerView> dropped = players.stream().filter(p -> Objects.equals(p.status, 2)).toList();
        if (live.size() != 1 || dropped.isEmpty() || live.size() + dropped.size() != players.size())
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "自动结算须恰好剩余一名在场玩家，且其余玩家均已掉落");
        List<Map<String, Object>> actions = jdbc.queryForList("SELECT id,player_id,action_type FROM bt_battle_action " +
                "WHERE tenant_id=? AND store_id=? AND battle_id=? AND action_type IN ('DROP','JOIN') " +
                "AND deleted_at IS NULL ORDER BY id DESC", TenantContext.tenantId(), TenantContext.storeId(), battle.id);
        List<Long> dropIds = new ArrayList<>();
        long firstDropId = Long.MAX_VALUE;
        for (Map<String, Object> row : actions) if ("DROP".equals(row.get("action_type"))) {
            dropIds.add(((Number) row.get("player_id")).longValue());
            firstDropId = Math.min(firstDropId, ((Number) row.get("id")).longValue());
        }
        for (Map<String, Object> row : actions) if ("JOIN".equals(row.get("action_type"))
                && ((Number) row.get("id")).longValue() > firstDropId)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "掉落后有新玩家加入，请先人工核对结算");
        Set<Long> droppedPlayers = dropped.stream().map(p -> p.playerId).collect(Collectors.toSet());
        if (dropIds.size() != dropped.size() || !droppedPlayers.equals(new HashSet<>(dropIds)))
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "掉落记录与参赛名单不一致，无法自动排名");
        Map<Long, BattlePlayerView> byId = players.stream().collect(Collectors.toMap(p -> p.playerId, p -> p));
        List<BattlePlayerView> order = new ArrayList<>(live);
        dropIds.forEach(playerId -> order.add(byId.get(playerId)));
        JsonNode rewards = parse(battle.snapshotJson).path("config").path("rewardsByRank");
        List<SettlementRankVO> ranking = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            int rank = i + 1, score = 0;
            for (JsonNode row : rewards) if (row.path("rank").asInt() == rank) score = row.path("score").asInt(0);
            if (score < 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "比赛模板名次积分不能为负数");
            ranking.add(new SettlementRankVO(order.get(i).sid, order.get(i).name, rank, score));
        }
        return new SingleTableSettlementPreview(battle.id, ranking);
    }

    @Transactional
    public BattleDetailVO settle(Long id, SettlementRequest req, String idemKey) {
        requireIdemKey(idemKey);
        String fingerprint = settlementFingerprint(req);
        BattleEntity battle = lock(id);
        requireMultiController(battle);
        BattleActionEntity previous = actionMapper.findByIdem(idemKey);
        if (previous != null) return priorSettlement(previous, id, fingerprint);
        if (tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), id).size() == 1)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "单桌比赛请按掉落顺序自动结算");
        return settleValidated(id, battle, req, idemKey, false);
    }

    private BattleDetailVO settleValidated(Long id, BattleEntity battle, SettlementRequest req, String idemKey, boolean auto) {
        String fingerprint = settlementFingerprint(req);
        requireStatus(battle, 2, "只有进行中的比赛可结算");

        // 先完整校验名单，再更新任何名次或发放任何资产。
        Set<Integer> ranks = new HashSet<>();
        Set<String> sids = new HashSet<>();
        List<BattlePlayerEntity> rankedPlayers = new ArrayList<>();
        for (RankInput in : req.players()) {
            if (in.rank() == null || in.rank() < 1) throw new BusinessException(ErrorCode.BAD_REQUEST, "名次必须为正整数");
            if (in.score() != null && in.score() < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "得分不能为负数");
            if (!sids.add(in.sid())) throw new BusinessException(ErrorCode.BAD_REQUEST, "同一玩家不能重复排名");
            if (!ranks.add(in.rank())) throw new BusinessException(ErrorCode.BAD_REQUEST, "名次重复");
            BattlePlayerEntity bp = requirePlayer(id, in.sid());
            if (bp.status == 3 || bp.status == 4) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "退赛玩家不能参与排名");
            rankedPlayers.add(bp);
        }
        for (int i = 0; i < req.players().size(); i++) {
            RankInput in = req.players().get(i);
            BattlePlayerEntity bp = rankedPlayers.get(i);
            bp.rankNo = in.rank(); bp.score = in.score() == null ? 0 : in.score();
            playerMapper.updateById(bp);
        }

        List<BattleConfig.RankReward> rewards = rankRewards(battle);
        JsonNode giftPrizes = parse(battle.snapshotJson).path("giftPrizes");
        for (RankInput in : req.players()) {
            PlayerEntity p = appPlayerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), in.sid());
            if (p == null) throw new BusinessException(ErrorCode.NOT_FOUND, "获奖玩家不存在");
            JsonNode gift = giftPrizes.path(String.valueOf(in.rank()));
            if (gift.isObject()) {
                jdbc.update("INSERT INTO mk_gift_voucher(tenant_id,store_id,player_id,gift_id,code,status,source_biz_id,choice_json,idempotency_key) VALUES(?,?,?,?,?,0,?,?,?)",
                        battle.tenantId,battle.storeId,p.id,gift.path("giftId").asLong(),com.somtop.modules.gift.application.GiftCodes.next(jdbc),
                        "BATTLE-"+id,gift.toString(),"battle:"+id+":gift:"+p.id+":"+in.rank());
            }
            for (int rewardIndex = 0; rewardIndex < rewards.size(); rewardIndex++) {
                BattleConfig.RankReward reward = rewards.get(rewardIndex);
                if (!Objects.equals(reward.rank(), in.rank()) || reward.itemId() == null
                        || reward.qty() == null || reward.qty() <= 0) continue;
                String rewardKey = "battle:" + id + ":reward:" + p.id + ":" + in.rank() + ":" + rewardIndex;
                assetService.grantItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), p.id,
                        reward.itemId(), reward.qty(), "BATTLE_REWARD", "BATTLE-" + id,
                        rewardKey, "比赛第 " + in.rank() + " 名奖励", reward.expireDays());
            }
        }
        creditSettlementPoints(id, req, rankedPlayers);
        rankRewardService.grantForSids(req.players().stream().map(RankInput::sid).toList());
        battle.status = 3; battle.endTime = LocalDateTime.now(); battle.settledAt = LocalDateTime.now();
        battleMapper.updateById(battle);
        workLog(battle);
        action(id, null, "SETTLE", Map.of("players", req.players().size(), "fingerprint", fingerprint, "auto", auto), idemKey);
        auditService.record("BATTLE_SETTLE", "BATTLE", id, 2, Map.of("playerCount", req.players().size()));
        return detail(id);
    }

    private void creditSettlementPoints(Long battleId, SettlementRequest req, List<BattlePlayerEntity> players) {
        if (req.players().stream().noneMatch(p -> p.score() != null && p.score() > 0)) return;
        List<Long> seasons = jdbc.queryForList("SELECT id FROM rk_season WHERE tenant_id=? AND store_id=? " +
                "AND status=1 AND deleted_at IS NULL ORDER BY id DESC LIMIT 1", Long.class,
                TenantContext.tenantId(), TenantContext.storeId());
        if (seasons.isEmpty()) return;
        Long seasonId = seasons.get(0);
        for (int i = 0; i < req.players().size(); i++) {
            int score = req.players().get(i).score() == null ? 0 : req.players().get(i).score();
            if (score == 0) continue;
            Long playerId = players.get(i).playerId;
            jdbc.update("INSERT INTO as_points_account(tenant_id,store_id,player_id,season_id,score) VALUES(?,?,?,?,?) " +
                    "ON DUPLICATE KEY UPDATE score=score+VALUES(score)", TenantContext.tenantId(), TenantContext.storeId(), playerId, seasonId, score);
            for (String table : List.of("as_points_log", "rk_score_log")) {
                jdbc.update("INSERT INTO " + table + "(tenant_id,store_id,player_id,season_id,source,score,biz_id) " +
                        "VALUES(?,?,?,?,?,?,?)", TenantContext.tenantId(), TenantContext.storeId(), playerId,
                        seasonId, "RANK", score, "BATTLE-" + battleId);
            }
        }
    }

    private List<BattleConfig.RankReward> rankRewards(BattleEntity battle) {
        List<BattleConfig.RankReward> result = new ArrayList<>();
        JsonNode config = parse(battle.snapshotJson).path("config");
        // rewardsByRank is the canonical format written by the template editor.
        // Prefer it over the legacy flat mirror so an old mirror cannot silently
        // pay out rewards that no longer match the current template snapshot.
        JsonNode byRank = config.path("rewardsByRank");
        if (byRank.isArray() && byRank.size() > 0) {
            appendRewardsByRank(result, byRank);
            return result;
        }
        JsonNode legacy = config.path("rankRewards");
        if (legacy.isArray()) {
            for (JsonNode reward : legacy) {
                result.add(new BattleConfig.RankReward(reward.path("rank").asInt(0), reward.path("itemId").asLong(0),
                        reward.path("qty").asInt(0), reward.path("expireDays").asInt(0)));
            }
        }
        return result;
    }

    private void appendRewardsByRank(List<BattleConfig.RankReward> result, JsonNode byRank) {
        for (JsonNode row : byRank) {
            int rank = row.path("rank").asInt(0);
            for (JsonNode item : row.path("items").isArray() ? row.path("items") : objectMapper.createArrayNode()) {
                result.add(new BattleConfig.RankReward(rank, item.path("itemId").asLong(0),
                        item.path("count").asInt(0), item.path("expireDays").asInt(0)));
            }
            if (row.path("packageItemId").isIntegralNumber()) {
                result.add(new BattleConfig.RankReward(rank, row.path("packageItemId").asLong(), 1, 0));
            }
            // 新格式必须显式给出酒卡道具，不能猜测门店默认卡种。
            if (row.path("drinkCardItemId").isIntegralNumber() && row.path("drinkCardQuantity").asLong() > 0) {
                result.add(new BattleConfig.RankReward(rank, row.path("drinkCardItemId").asLong(),
                        row.path("drinkCardQuantity").asInt(), row.path("expireDays").asInt(0)));
            }
        }
    }

    private String settlementFingerprint(SettlementRequest req) {
        List<Map<String, Object>> rankings = req.players().stream()
                .sorted(Comparator.comparing(RankInput::sid, Comparator.nullsFirst(String::compareTo))
                        .thenComparing(RankInput::rank, Comparator.nullsFirst(Integer::compareTo)))
                .map(in -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("sid", in.sid()); row.put("rank", in.rank()); row.put("score", in.score() == null ? 0 : in.score());
                    return row;
                }).toList();
        try { return objectMapper.writeValueAsString(rankings); }
        catch (Exception e) { throw new BusinessException(ErrorCode.BAD_REQUEST, "结算名单格式不正确"); }
    }

    private BattleDetailVO priorSettlement(BattleActionEntity previous, Long battleId, String fingerprint) {
        if (!Objects.equals(previous.tenantId, TenantContext.tenantId()) || !Objects.equals(previous.storeId, TenantContext.storeId())
                || !Objects.equals(previous.battleId, battleId) || !"SETTLE".equals(previous.actionType)
                || !fingerprint.equals(parse(previous.payloadJson).path("fingerprint").asText())) {
            throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已被其他结算名单使用");
        }
        return detail(battleId);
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
        int previousStatus = battle.status == null ? -1 : battle.status;
        // 比赛未结算时作废，退回本场已扣的报名/Rebuy/Add-on 游戏卡；已结算比赛不自动冲销结算和奖励。
        int refundedCards = previousStatus == 1 || previousStatus == 2 ? refundBattleGameCards(id) : 0;
        battle.status = 4; battle.voidReason = req.reason(); battle.endTime = LocalDateTime.now();
        battleMapper.updateById(battle);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reason", req.reason()); payload.put("confirm", Boolean.TRUE.equals(req.confirm()));
        payload.put("refundedCards", refundedCards);
        action(id, null, "VOID", payload, idemKey);
        auditService.record("BATTLE_VOID", "BATTLE", id, 2, Map.of("reason", req.reason(), "refundedCards", refundedCards));
        return detail(id);
    }

    /** Return all game cards consumed by this battle's join/rebuy/add-on operations. */
    private int refundBattleGameCards(Long battleId) {
        List<Map<String, Object>> logs = jdbc.queryForList(
                "SELECT id,player_id AS playerId,item_id AS itemId,change_qty AS changeQty FROM as_item_log " +
                        "WHERE tenant_id=? AND store_id=? AND biz_id=? AND biz_type IN ('BATTLE_JOIN','BATTLE_REBUY','BATTLE_ADD_ON') " +
                        "AND change_qty<0 AND deleted_at IS NULL ORDER BY id",
                TenantContext.tenantId(), TenantContext.storeId(), "BATTLE-" + battleId);
        int refunded = 0;
        for (Map<String, Object> log : logs) {
            long qty = -((Number) log.get("changeQty")).longValue();
            if (qty <= 0) continue;
            assetService.grantItemForBiz(TenantContext.tenantId(), TenantContext.storeId(),
                    ((Number) log.get("playerId")).longValue(), ((Number) log.get("itemId")).longValue(), qty,
                    "BATTLE_REFUND", "BATTLE-" + battleId,
                    "battle:" + battleId + ":void-refund:" + log.get("id"),
                    "比赛作废退回游戏卡", null);
            refunded += (int) qty;
        }
        return refunded;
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

    private void requireIdemKey(String key) {
        if (key == null || key.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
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
        return roles.stream().anyMatch(r -> Objects.equals(r.storeId, TenantContext.storeId())
                && ("MANAGER".equals(r.roleKey) || "OWNER".equals(r.roleKey)));
    }

    private void requireMultiController(BattleEntity battle) {
        if (tableMapper.listByBattle(TenantContext.tenantId(), TenantContext.storeId(), battle.id).size() < 2) return;
        if (!isManagerOrOwner() || !Objects.equals(battle.createdBy, TenantContext.userId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅创建本场比赛的总控店长可操作");
        }
    }

    private BattleVO toVO(BattleEntity b) {
        BattleTemplateEntity t = templateMapper.findOne(b.templateId, b.tenantId, b.storeId);
        String templateName = t == null ? "" : t.name;
        String type = t == null ? null : t.battleType;
        String code = t == null ? null : t.code;
        List<BattleTableEntity> tables = tableMapper.listByBattle(b.tenantId, b.storeId, b.id);
        String tableNames = tables.stream().map(x -> x.tableName).collect(Collectors.joining("、"));
        int playerCount = playerMapper.countByBattle(b.tenantId, b.storeId, b.id);
        return new BattleVO(b.id, b.name, b.status, templateName, b.roomName, b.openTime, b.status < 2 ? null : b.startTime,
                playerCount, tables.size(), type, code, b.templateVersion, tableNames, b.expectedStartAt, b.createdAt,
                b.settledAt, b.endTime, b.createdByName, b.pendingCount == null ? 0 : b.pendingCount,
                b.confirmedCount == null ? 0 : b.confirmedCount, b.remark);
    }

    private BattleVO toVO(BattleView v) {
        return new BattleVO(v.id, v.name, v.status, v.templateName, v.roomName, v.openTime, v.status < 2 ? null : v.startTime,
                v.playerCount, v.tableCount, v.battleType, v.templateCode, v.templateVersion, v.tableNames, v.expectedStartAt,
                v.createdAt, v.settledAt, v.endTime, v.createdByName, v.pendingCount == null ? 0 : v.pendingCount,
                v.confirmedCount == null ? 0 : v.confirmedCount, v.remark);
    }
}
