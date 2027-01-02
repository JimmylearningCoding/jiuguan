package com.somtop.modules.battle.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.battle.api.dto.BattleDtos.TableAssignmentBoardVO;
import com.somtop.modules.battle.api.dto.BattleDtos.TableAssignmentVO;
import com.somtop.modules.battle.domain.BattleEntity;
import com.somtop.modules.battle.domain.BattleTableEntity;
import com.somtop.modules.battle.infrastructure.BattleMapper;
import com.somtop.modules.battle.infrastructure.BattleTableMapper;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** P06 暂定业务规则：自行认领、店长交接；只用于权限与审计，不计算工时或工资。 */
@Service
public class BattleTableAssignmentService {
    private final BattleMapper battleMapper;
    private final BattleTableMapper tableMapper;
    private final MembershipMapper membershipMapper;
    private final AuditService auditService;
    private final JdbcTemplate jdbc;

    public BattleTableAssignmentService(BattleMapper battleMapper, BattleTableMapper tableMapper,
                                        MembershipMapper membershipMapper, AuditService auditService, JdbcTemplate jdbc) {
        this.battleMapper = battleMapper;
        this.tableMapper = tableMapper;
        this.membershipMapper = membershipMapper;
        this.auditService = auditService;
        this.jdbc = jdbc;
    }

    public TableAssignmentBoardVO board(Long battleId) {
        requireBattle(battleId);
        boolean manager = isManagerOrOwner();
        List<Object> args = new ArrayList<>(List.of(TenantContext.tenantId(), TenantContext.storeId(), battleId));
        String scope = manager ? "" : " AND (a.ended_at IS NULL OR a.dealer_id=?) ";
        if (!manager) args.add(TenantContext.userId());
        List<TableAssignmentVO> assignments = jdbc.queryForList(assignmentSelect() +
                        "WHERE a.tenant_id=? AND a.store_id=? AND a.battle_id=? " + scope +
                        "ORDER BY a.table_id,a.started_at DESC,a.id DESC LIMIT 200", args.toArray())
                .stream().map(this::assignment).toList();

        List<Object> actionArgs = new ArrayList<>(List.of(TenantContext.tenantId(), TenantContext.storeId(), battleId));
        String actionScope = manager ? "" : " AND a.operator_id=? ";
        if (!manager) actionArgs.add(TenantContext.userId());
        List<Map<String, Object>> operations = jdbc.queryForList(
                "SELECT a.id,a.player_id AS playerId,p.sid,p.name AS playerName,a.action_type AS actionType," +
                        "a.payload_json AS payloadJson,a.operator_id AS operatorId,u.nickname AS operatorName,a.created_at AS createdAt " +
                        "FROM bt_battle_action a LEFT JOIN as_player p ON p.id=a.player_id " +
                        "LEFT JOIN id_user u ON u.id=a.operator_id " +
                        "WHERE a.tenant_id=? AND a.store_id=? AND a.battle_id=? AND a.deleted_at IS NULL " + actionScope +
                        "ORDER BY a.id DESC LIMIT 100", actionArgs.toArray());

        List<Object> auditArgs = new ArrayList<>(List.of(TenantContext.tenantId(), TenantContext.storeId(), battleId));
        String auditScope = manager ? "" : " AND a.user_id=? ";
        if (!manager) auditArgs.add(TenantContext.userId());
        List<Map<String, Object>> audits = jdbc.queryForList(
                "SELECT a.id,a.action,a.result,a.params_json AS paramsJson,a.user_id AS operatorId," +
                        "u.nickname AS operatorName,a.created_at AS createdAt FROM sys_audit_log a " +
                        "LEFT JOIN id_user u ON u.id=a.user_id " +
                        "WHERE a.tenant_id=? AND a.store_id=? AND a.target_type='BATTLE' AND a.target_id=? AND a.deleted_at IS NULL " +
                        "AND (a.action LIKE 'BATTLE_TABLE_%' OR a.action IN " +
                        "('BATTLE_CHIPS_ZERO','BATTLE_REBUY','BATTLE_ADD_ON','BATTLE_DROP','BATTLE_WITHDRAW')) " + auditScope +
                        "ORDER BY a.id DESC LIMIT 100", auditArgs.toArray());
        return new TableAssignmentBoardVO(assignments, operations, audits);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TableAssignmentBoardVO claim(Long battleId, Long tableId) {
        requireDealer();
        BattleEntity battle = lockBattle(battleId);
        if (battle.status == null || battle.status >= 3) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "已结束比赛不能认领牌桌");
        BattleTableEntity table = lockTable(battleId, tableId);
        if (table.closedAt != null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该牌桌已在拼桌后关闭");
        Map<String, Object> active = activeForUpdate(table.id);
        if (active != null) {
            if (Objects.equals(number(active.get("dealer_id")), TenantContext.userId())) return board(battleId);
            throw new BusinessException(ErrorCode.FORBIDDEN, "该桌已有主荷官，请联系店长交接");
        }
        requireNoOtherActiveBattle(TenantContext.userId(), battleId);
        insertAssignment(battle, table, TenantContext.userId(), "SELF_CLAIM");
        auditService.record("BATTLE_TABLE_CLAIM", "BATTLE", battleId, 1,
                Map.of("tableId", table.id, "dealerId", TenantContext.userId(), "source", "SELF_CLAIM"));
        return board(battleId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TableAssignmentBoardVO transfer(Long battleId, Long tableId, Long dealerId, String reason) {
        requireManager();
        if (dealerId == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择接任荷官");
        requireActiveDealer(dealerId);
        BattleEntity battle = lockBattle(battleId);
        if (battle.status == null || battle.status >= 3) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "已结束比赛不能交接牌桌");
        BattleTableEntity table = lockTable(battleId, tableId);
        if (table.closedAt != null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该牌桌已在拼桌后关闭");
        Map<String, Object> active = activeForUpdate(table.id);
        if (active != null && Objects.equals(number(active.get("dealer_id")), dealerId)) return board(battleId);
        requireNoOtherActiveBattle(dealerId, battleId);
        if (active != null) {
            long previousDealer = number(active.get("dealer_id"));
            jdbc.update("UPDATE bt_dealer_table_assignment SET ended_at=NOW(3),ended_by=?,end_reason=? " +
                            "WHERE id=? AND ended_at IS NULL", TenantContext.userId(),
                    endReason("MANAGER_TRANSFER", reason), active.get("id"));
            auditService.record("BATTLE_TABLE_TRANSFER", "BATTLE", battleId, 2, Map.of(
                    "tableId", table.id, "fromDealerId", previousDealer, "toDealerId", dealerId));
        } else {
            auditService.record("BATTLE_TABLE_TRANSFER", "BATTLE", battleId, 2,
                    Map.of("tableId", table.id, "toDealerId", dealerId, "previous", "UNASSIGNED"));
        }
        insertAssignment(battle, table, dealerId, "MANAGER_TRANSFER");
        return board(battleId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TableAssignmentBoardVO revoke(Long battleId, Long tableId, String reason) {
        requireManager();
        lockBattle(battleId);
        BattleTableEntity table = lockTable(battleId, tableId);
        Map<String, Object> active = activeForUpdate(table.id);
        if (active == null) return board(battleId);
        long dealerId = number(active.get("dealer_id"));
        jdbc.update("UPDATE bt_dealer_table_assignment SET ended_at=NOW(3),ended_by=?,end_reason=? " +
                        "WHERE id=? AND ended_at IS NULL", TenantContext.userId(),
                endReason("MANAGER_REVOKE", reason), active.get("id"));
        auditService.record("BATTLE_TABLE_REVOKE", "BATTLE", battleId, 2,
                Map.of("tableId", table.id, "dealerId", dealerId));
        return board(battleId);
    }

    /**
     * 已落座玩家写操作共用：比赛锁已序列化交接，此处再锁有效认领，按数据库原桌授权。
     * 返回认领 ID 供成功动作留档；客户端 tableId 不参与选择授权桌。
     */
    @Transactional
    public long requireLiveTableAccess(Long battleId, Long originalTableId, Long playerId, String actionType) {
        if (originalTableId == null) throw new BusinessException(ErrorCode.FORBIDDEN, "玩家原桌尚未确认，不能执行现场操作");
        if (isManagerOrOwner()) throw new BusinessException(ErrorCode.FORBIDDEN, "店长/老板仅可监控、交接或撤销，不能代办玩家现场操作");
        if (!hasCurrentRole("DEALER")) throw new BusinessException(ErrorCode.FORBIDDEN, "仅本桌有效主荷官可执行玩家现场操作");
        Map<String, Object> active = activeForUpdate(originalTableId);
        if (active == null || !Objects.equals(number(active.get("battle_id")), battleId)
                || !Objects.equals(number(active.get("dealer_id")), TenantContext.userId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅玩家原桌的当前主荷官可执行此操作，请先认领或联系店长交接");
        }
        return number(active.get("id"));
    }

    /** 控制器在业务事务回滚后记录失败结果；不写 bt_battle_action，不伪装成已发生动作。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPlayerFailure(Long battleId, String sid, Long submittedTableId, String actionType, String message) {
        auditService.record(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId(),
                actionType, "BATTLE", battleId, 1, Map.of("playerSid", sid == null ? "" : sid,
                        "submittedTableId", submittedTableId == null ? "" : submittedTableId,
                        "error", message == null ? "操作被拒绝" : message), "FAIL");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAssignmentFailure(Long battleId, Long tableId, String actionType, String message) {
        auditService.record(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId(),
                actionType, "BATTLE", battleId, 1, Map.of("tableId", tableId,
                        "error", message == null ? "操作被拒绝" : message), "FAIL");
    }

    private void insertAssignment(BattleEntity battle, BattleTableEntity table, Long dealerId, String source) {
        try {
            jdbc.update("INSERT INTO bt_dealer_table_assignment(tenant_id,store_id,battle_id,table_id,dealer_id,assigned_by,source) " +
                            "VALUES(?,?,?,?,?,?,?)", battle.tenantId, battle.storeId, battle.id, table.id,
                    dealerId, TenantContext.userId(), source);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "该桌刚刚已被其他荷官认领，请刷新负责人");
        }
    }

    // Use the unique active-table key. The assignment writers already hold the battle
    // and table rows, so READ_COMMITTED need not lock a missing assignment's index gap.
    private Map<String, Object> activeForUpdate(Long tableId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,battle_id,dealer_id FROM bt_dealer_table_assignment " +
                "WHERE tenant_id=? AND store_id=? AND active_table_key=? FOR UPDATE",
                TenantContext.tenantId(), TenantContext.storeId(), tableId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** Lock the dealer account so claims for different battles cannot pass the check together. */
    private void requireNoOtherActiveBattle(Long dealerId, Long battleId) {
        jdbc.queryForList("SELECT id FROM id_user WHERE tenant_id=? AND id=? FOR UPDATE",
                TenantContext.tenantId(), dealerId);
        List<Map<String, Object>> otherBattles = jdbc.queryForList(
                "SELECT b.id,b.name FROM bt_dealer_table_assignment a " +
                        "JOIN bt_battle b ON b.id=a.battle_id AND b.tenant_id=a.tenant_id AND b.store_id=a.store_id " +
                        "WHERE a.tenant_id=? AND a.store_id=? AND a.dealer_id=? AND a.ended_at IS NULL " +
                        "AND b.status<3 AND b.deleted_at IS NULL AND a.battle_id<>? LIMIT 1",
                TenantContext.tenantId(), TenantContext.storeId(), dealerId, battleId);
        if (!otherBattles.isEmpty()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR,
                    "该荷官已认领比赛「" + otherBattles.get(0).get("name") + "」，请先撤销或交接原比赛牌桌");
        }
        List<Map<String, Object>> otherTables = jdbc.queryForList(
                "SELECT t.table_name FROM bt_dealer_table_assignment a " +
                        "JOIN bt_battle_table t ON t.id=a.table_id AND t.tenant_id=a.tenant_id AND t.store_id=a.store_id " +
                        "WHERE a.tenant_id=? AND a.store_id=? AND a.dealer_id=? AND a.battle_id=? " +
                        "AND a.ended_at IS NULL LIMIT 1",
                TenantContext.tenantId(), TenantContext.storeId(), dealerId, battleId);
        if (!otherTables.isEmpty()) throw new BusinessException(ErrorCode.BUSINESS_ERROR,
                "该荷官已认领本场「" + otherTables.get(0).get("table_name") + "」，一人只能负责一桌");
    }

    private BattleEntity lockBattle(Long id) {
        BattleEntity battle = battleMapper.lock(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
        return battle;
    }

    private BattleTableEntity lockTable(Long battleId, Long tableId) {
        BattleTableEntity table = tableMapper.lockOne(tableId, TenantContext.tenantId(), TenantContext.storeId(), battleId);
        if (table == null) throw new BusinessException(ErrorCode.NOT_FOUND, "牌桌不属于本场比赛");
        return table;
    }

    private void requireBattle(Long id) {
        BattleEntity battle = battleMapper.findOne(id, TenantContext.tenantId(), TenantContext.storeId());
        if (battle == null) throw new BusinessException(ErrorCode.NOT_FOUND, "比赛不存在");
    }

    private void requireDealer() {
        if (isManagerOrOwner() || !hasCurrentRole("DEALER")) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅普通荷官可自行认领空桌，已有负责人须由店长交接");
        }
    }

    private void requireManager() {
        if (!isManagerOrOwner()) throw new BusinessException(ErrorCode.FORBIDDEN, "仅店长/老板可交接或撤销牌桌负责人");
    }

    private void requireActiveDealer(Long dealerId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT m.user_id FROM id_membership m " +
                        "JOIN id_role r ON r.id=m.role_id AND r.status=1 AND r.role_key='DEALER' " +
                        "JOIN id_user u ON u.id=m.user_id AND u.status=1 AND u.tenant_id=m.tenant_id " +
                        "WHERE m.tenant_id=? AND m.store_id=? AND m.user_id=? AND m.status=1 AND m.deleted_at IS NULL",
                TenantContext.tenantId(), TenantContext.storeId(), dealerId);
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "接任账号不是本店启用中的荷官");
    }

    private boolean hasCurrentRole(String roleKey) {
        return membershipMapper.listByUser(TenantContext.tenantId(), TenantContext.userId()).stream()
                .anyMatch(r -> Objects.equals(r.storeId, TenantContext.storeId()) && roleKey.equals(r.roleKey));
    }

    private boolean isManagerOrOwner() {
        return membershipMapper.listByUser(TenantContext.tenantId(), TenantContext.userId()).stream()
                .anyMatch(r -> Objects.equals(r.storeId, TenantContext.storeId())
                        && ("MANAGER".equals(r.roleKey) || "OWNER".equals(r.roleKey)));
    }

    private String assignmentSelect() {
        return "SELECT a.*,t.table_name AS tableName,u.nickname AS dealerName,ab.nickname AS assignedByName," +
                "eb.nickname AS endedByName,(a.ended_at IS NULL) AS active FROM bt_dealer_table_assignment a " +
                "JOIN bt_battle_table t ON t.id=a.table_id AND t.tenant_id=a.tenant_id AND t.store_id=a.store_id " +
                "LEFT JOIN id_user u ON u.id=a.dealer_id LEFT JOIN id_user ab ON ab.id=a.assigned_by " +
                "LEFT JOIN id_user eb ON eb.id=a.ended_by ";
    }

    private TableAssignmentVO assignment(Map<String, Object> r) {
        return new TableAssignmentVO(number(r.get("id")), number(r.get("battle_id")), number(r.get("table_id")),
                (String) r.get("tableName"), number(r.get("dealer_id")), (String) r.get("dealerName"),
                number(r.get("assigned_by")), (String) r.get("assignedByName"), (String) r.get("source"),
                time(r.get("started_at")), time(r.get("ended_at")),
                r.get("ended_by") == null ? null : number(r.get("ended_by")), (String) r.get("endedByName"),
                (String) r.get("end_reason"), number(r.get("active")) != 0);
    }

    private long number(Object value) {
        if (value instanceof Number n) return n.longValue();
        if (value == null) return 0;
        return Long.parseLong(value.toString());
    }

    private LocalDateTime time(Object value) {
        return value instanceof Timestamp t ? t.toLocalDateTime() : (LocalDateTime) value;
    }

    private String endReason(String type, String reason) {
        String suffix = reason == null || reason.isBlank() ? "" : "：" + reason.trim();
        return type + suffix;
    }
}
