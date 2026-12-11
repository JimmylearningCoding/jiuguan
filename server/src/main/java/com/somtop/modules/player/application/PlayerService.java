package com.somtop.modules.player.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.asset.domain.WalletEntity;
import com.somtop.modules.asset.infrastructure.WalletMapper;
import com.somtop.modules.identity.infrastructure.CustomerMapper;
import com.somtop.modules.player.api.dto.PlayerDtos.*;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.domain.PlayerView;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PlayerService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final PlayerMapper playerMapper;
    private final WalletMapper walletMapper;
    private final CustomerMapper customerMapper;
    private final AuditService auditService;
    private final JdbcTemplate jdbc;

    public PlayerService(PlayerMapper playerMapper, WalletMapper walletMapper, CustomerMapper customerMapper,
                         AuditService auditService, JdbcTemplate jdbc) {
        this.playerMapper = playerMapper;
        this.walletMapper = walletMapper;
        this.customerMapper = customerMapper;
        this.auditService = auditService;
        this.jdbc = jdbc;
    }

    @Transactional
    /** Player consumption and receipt ledger built from orders/payments/refunds. */
    public Map<String, Object> transactions(String sid, int page, int pageSize) {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId();
        PlayerView player = playerMapper.findBySid(tenantId, storeId, sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        Long playerId = player.id;
        long consumption = jdbc.queryForObject(
                "SELECT COALESCE(SUM(total_cent),0) FROM od_order WHERE tenant_id=? AND store_id=? AND player_id=? " +
                        "AND status<>3 AND deleted_at IS NULL", Long.class, tenantId, storeId, playerId);
        long receipts = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=? AND store_id=? AND player_id=? " +
                        "AND status=1 AND deleted_at IS NULL", Long.class, tenantId, storeId, playerId);
        long refunds = jdbc.queryForObject(
                "SELECT COALESCE(SUM(r.amount_cent),0) FROM pm_refund r JOIN pm_payment p ON p.id=r.payment_id " +
                        "AND p.tenant_id=r.tenant_id AND p.store_id=r.store_id WHERE r.tenant_id=? AND r.store_id=? " +
                        "AND p.player_id=? AND r.status=1 AND r.deleted_at IS NULL", Long.class, tenantId, storeId, playerId);
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.addAll(jdbc.queryForList(
                "SELECT o.id AS id,'ORDER' AS kind,o.created_at AS occurredAt,o.total_cent AS amountCent,o.status AS status," +
                        "o.delivery_type AS deliveryType,o.delivery_position AS deliveryPosition," +
                        "(SELECT GROUP_CONCAT(CONCAT(i.name,'×',oi.quantity) SEPARATOR '、') FROM od_order_item oi " +
                        " JOIN it_item i ON i.id=oi.item_id AND i.tenant_id=oi.tenant_id AND i.store_id=oi.store_id " +
                        " WHERE oi.order_id=o.id AND oi.deleted_at IS NULL) AS description " +
                        "FROM od_order o WHERE o.tenant_id=? AND o.store_id=? AND o.player_id=? AND o.deleted_at IS NULL",
                tenantId, storeId, playerId));
        rows.addAll(jdbc.queryForList(
                "SELECT p.id AS id,'PAYMENT' AS kind,COALESCE(p.paid_at,p.created_at) AS occurredAt,p.amount_cent AS amountCent," +
                        "p.status AS status,p.method AS method,p.biz_type AS bizType,p.biz_id AS bizId,p.remark AS description " +
                        "FROM pm_payment p WHERE p.tenant_id=? AND p.store_id=? AND p.player_id=? AND p.deleted_at IS NULL",
                tenantId, storeId, playerId));
        rows.addAll(jdbc.queryForList(
                "SELECT r.id AS id,'REFUND' AS kind,COALESCE(r.refunded_at,r.created_at) AS occurredAt," +
                        "(-r.amount_cent) AS amountCent,r.status AS status,r.method AS method,r.reason AS description " +
                        "FROM pm_refund r JOIN pm_payment p ON p.id=r.payment_id AND p.tenant_id=r.tenant_id AND p.store_id=r.store_id " +
                        "WHERE r.tenant_id=? AND r.store_id=? AND p.player_id=? AND r.deleted_at IS NULL AND r.status=1",
                tenantId, storeId, playerId));
        rows.sort((a, b) -> String.valueOf(b.get("occurredAt")).compareTo(String.valueOf(a.get("occurredAt"))));
        int p = Math.max(1, page), size = Math.min(100, Math.max(1, pageSize));
        int from = Math.min(rows.size(), (p - 1) * size), to = Math.min(rows.size(), from + size);
        return Map.of("player", player, "summary", Map.of("consumptionCent", consumption,
                "receiptCent", receipts, "refundCent", refunds, "netCent", receipts - refunds),
                "rows", rows.subList(from, to), "total", rows.size(), "page", p, "pageSize", size);
    }

    public PageResponse page(String keyword, int page, int pageSize) {
        ensureCustomersHavePlayers(TenantContext.tenantId(), TenantContext.storeId());
        int p = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Long tenantId = TenantContext.tenantId();
        Long storeId = TenantContext.storeId();
        List<PlayerVO> rows = playerMapper.page(tenantId, storeId, kw, (p - 1) * size, size).stream().map(this::toVO).toList();
        return new PageResponse(rows, playerMapper.count(tenantId, storeId, kw), p, size);
    }

    /** Repair legacy customer-only accounts: every customer in this store must also be a player. */
    private void ensureCustomersHavePlayers(Long tenantId, Long storeId) {
        List<Map<String, Object>> customers = jdbc.queryForList("SELECT c.id,c.phone,c.nickname,c.avatar_url AS avatarUrl " +
                "FROM id_customer c WHERE c.tenant_id=? AND c.deleted_at IS NULL " +
                "AND NOT EXISTS (SELECT 1 FROM as_player p WHERE p.tenant_id=c.tenant_id AND p.store_id=? " +
                "AND p.customer_id=c.id AND p.deleted_at IS NULL) LIMIT 500", tenantId, storeId);
        for (Map<String, Object> c : customers) {
            ensureCustomerPlayer(tenantId, storeId, ((Number) c.get("id")).longValue(), (String) c.get("phone"),
                    (String) c.get("nickname"), (String) c.get("avatarUrl"));
        }
    }

    public PlayerView require(String sid) {
        PlayerView player = playerMapper.findBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return player;
    }

    @Transactional
    public PlayerVO create(String name, String phone, String avatarUrl) {
        return createInternal(TenantContext.tenantId(), TenantContext.storeId(), name, phone, avatarUrl, null);
    }

    /** Customer and player are 1:1: every customer gets a zero-asset player, never an "unopened customer" state. */
    @Transactional
    public void ensureCustomerPlayer(Long tenantId, Long storeId, Long customerId, String phone, String name, String avatarUrl) {
        PlayerEntity existing = playerMapper.findByCustomer(tenantId, storeId, customerId);
        if (existing != null) {
            ensureCustomerStore(tenantId, storeId, customerId, existing.id, true);
            return;
        }
        PlayerEntity unbound = playerMapper.findUnboundByPhone(tenantId, storeId, phone);
        if (unbound != null) {
            if (playerMapper.bindCustomer(tenantId, storeId, unbound.id, customerId) != 1)
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该玩家已被其他顾客绑定");
            ensureWallet(tenantId, storeId, unbound.id);
            ensureCustomerStore(tenantId, storeId, customerId, unbound.id, true);
            auditService.record("PLAYER_BIND_CUSTOMER", "PLAYER", unbound.id, 2, Map.of("customerId", customerId, "phone", phone));
            return;
        }
        PlayerVO player = createInternal(tenantId, storeId, name == null || name.isBlank() ? "顾客" + phone.substring(Math.max(0, phone.length() - 4)) : name,
                phone, avatarUrl, customerId);
        ensureCustomerStore(tenantId, storeId, customerId, player.id(), true);
    }

    /** First-time customer registration: update the existing customer player profile. */
    @Transactional
    public void ensureRegisteredPlayer(Long tenantId, Long storeId, Long customerId, String phone, String name, String avatarUrl) {
        PlayerEntity existing = playerMapper.findByCustomer(tenantId, storeId, customerId);
        if (existing != null) {
            if (name != null && !name.isBlank()) existing.name = name;
            if (avatarUrl != null && !avatarUrl.isBlank()) existing.avatarUrl = avatarUrl;
            playerMapper.updateById(existing);
            ensureCustomerStore(tenantId, storeId, customerId, existing.id, true);
            return;
        }
        ensureCustomerPlayer(tenantId, storeId, customerId, phone, name, avatarUrl);
    }

    private PlayerVO createInternal(Long tenantId, Long storeId, String name, String phone, String avatarUrl, Long customerId) {
        String sid = nextSid(tenantId, storeId);
        PlayerEntity player = new PlayerEntity();
        player.tenantId = tenantId; player.storeId = storeId; player.sid = sid;
        player.customerId = customerId; player.name = name; player.phone = phone; player.avatarUrl = avatarUrl;
        player.status = 1; player.specialScore = 0;
        playerMapper.insert(player);
        ensureWallet(tenantId, storeId, player.id);
        auditService.record("PLAYER_CREATE", "PLAYER", player.id, 1, Map.of("sid", sid, "name", name, "customerId", customerId == null ? 0 : customerId));
        return toVO(playerMapper.findBySid(tenantId, storeId, sid));
    }

    private void ensureWallet(Long tenantId, Long storeId, Long playerId) {
        if (walletMapper.find(tenantId, storeId, playerId) != null) return;
        WalletEntity wallet = new WalletEntity();
        wallet.tenantId = tenantId; wallet.storeId = storeId; wallet.playerId = playerId;
        wallet.principalCent = 0L; wallet.bonusCent = 0L; wallet.frozenCent = 0L; wallet.version = 1;
        walletMapper.insert(wallet);
    }

    private void ensureCustomerStore(Long tenantId, Long storeId, Long customerId, Long playerId, boolean ignoreConflict) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT player_id FROM id_customer_store WHERE tenant_id=? AND store_id=? AND customer_id=? AND deleted_at IS NULL",
                tenantId, storeId, customerId);
        if (rows.isEmpty()) {
            jdbc.update("INSERT INTO id_customer_store(tenant_id,store_id,customer_id,player_id,last_login_at) VALUES(?,?,?,?,NOW(3))",
                    tenantId, storeId, customerId, playerId);
            return;
        }
        Number bound = (Number) rows.get(0).get("player_id");
        if (bound != null && bound.longValue() != playerId && !ignoreConflict)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该顾客已绑定另一个玩家");
    }

    @Transactional
    public void update(String sid, String name, String phone, String avatarUrl, Integer status) {
        PlayerEntity player = playerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        if (name != null && !name.isBlank()) player.name = name;
        if (phone != null) player.phone = phone;
        if (avatarUrl != null) player.avatarUrl = avatarUrl;
        if (status != null) {
            if (status != 0 && status != 1) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法状态");
            player.status = status;
        }
        playerMapper.updateById(player);
        auditService.record("PLAYER_UPDATE", "PLAYER", player.id, 1, Map.of("sid", sid));
    }

    public PlayerEntity findEntity(String sid) {
        PlayerEntity player = playerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return player;
    }

    private String nextSid(Long tenantId, Long storeId) {
        for (int i = 0; i < 5; i++) {
            String sid = "P" + (System.currentTimeMillis() % 10_000_000_000L) + String.format("%03d", RANDOM.nextInt(1000));
            if (playerMapper.countBySid(tenantId, storeId, sid) == 0) return sid;
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "无法生成玩家 ID");
    }

    private PlayerVO toVO(PlayerView p) {
        return new PlayerVO(p.id, p.sid, p.customerId, p.name, p.phone, p.avatarUrl, p.status,
                p.specialScore, p.principalCent == null ? 0 : p.principalCent,
                p.bonusCent == null ? 0 : p.bonusCent, p.frozenCent == null ? 0 : p.frozenCent,
                p.createdAt == null ? null : p.createdAt.toString());
    }
}
