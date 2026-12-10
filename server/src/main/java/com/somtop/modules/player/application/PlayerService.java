package com.somtop.modules.player.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.asset.domain.WalletEntity;
import com.somtop.modules.asset.infrastructure.WalletMapper;
import com.somtop.modules.identity.domain.CustomerEntity;
import com.somtop.modules.identity.infrastructure.CustomerMapper;
import com.somtop.modules.player.api.dto.PlayerDtos.*;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.domain.PlayerView;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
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

    public List<Map<String, Object>> pendingCustomers(String keyword) {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId();
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return jdbc.queryForList("SELECT c.id,c.phone,c.nickname,c.avatar_url AS avatarUrl," +
                "c.registration_completed AS registrationCompleted,c.created_at AS createdAt " +
                "FROM id_customer c WHERE c.tenant_id=? AND c.deleted_at IS NULL " +
                "AND NOT EXISTS (SELECT 1 FROM as_player p WHERE p.tenant_id=c.tenant_id AND p.store_id=? " +
                "AND p.customer_id=c.id AND p.deleted_at IS NULL) " +
                "AND (? IS NULL OR c.phone LIKE CONCAT('%',?,'%') OR c.nickname LIKE CONCAT('%',?,'%')) " +
                "ORDER BY c.id DESC LIMIT 100", tenantId, storeId, kw, kw, kw);
    }

    public PageResponse page(String keyword, int page, int pageSize) {
        int p = Math.max(1, page);
        int size = Math.min(100, Math.max(1, pageSize));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Long tenantId = TenantContext.tenantId();
        Long storeId = TenantContext.storeId();
        List<PlayerVO> rows = playerMapper.page(tenantId, storeId, kw, (p - 1) * size, size).stream().map(this::toVO).toList();
        return new PageResponse(rows, playerMapper.count(tenantId, storeId, kw), p, size);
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

    /** Staff opens a player asset and binds it to the customer account with this verified phone. */
    @Transactional
    public PlayerVO openCard(String phone, String name, String avatarUrl) {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId();
        CustomerEntity customer = customerMapper.findByPhone(tenantId, phone == null ? "" : phone.trim());
        if (customer == null) throw new BusinessException(ErrorCode.NOT_FOUND, "顾客账号不存在，请让顾客先登录一次");
        if (customer.status == null || customer.status != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "顾客账号已停用");
        PlayerEntity existing = playerMapper.findByCustomer(tenantId, storeId, customer.id);
        if (existing != null) {
            ensureCustomerStore(tenantId, storeId, customer.id, existing.id, false);
            return toVO(playerMapper.findBySid(tenantId, storeId, existing.sid));
        }
        PlayerEntity unbound = playerMapper.findUnboundByPhone(tenantId, storeId, phone.trim());
        if (unbound != null) {
            if (playerMapper.bindCustomer(tenantId, storeId, unbound.id, customer.id) != 1)
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该玩家已被其他顾客绑定");
            ensureWallet(tenantId, storeId, unbound.id);
            ensureCustomerStore(tenantId, storeId, customer.id, unbound.id, false);
            auditService.record("PLAYER_BIND_CUSTOMER", "PLAYER", unbound.id, 1, Map.of("customerId", customer.id, "phone", phone));
            return toVO(playerMapper.findBySid(tenantId, storeId, unbound.sid));
        }
        PlayerVO player = createInternal(tenantId, storeId, name == null || name.isBlank() ? customer.nickname : name,
                phone.trim(), avatarUrl, customer.id);
        ensureCustomerStore(tenantId, storeId, customer.id, player.id(), false);
        return player;
    }

    /** First-time customer registration: create a zero-asset player and bind it, or bind an existing unlinked player. */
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
        PlayerEntity unbound = playerMapper.findUnboundByPhone(tenantId, storeId, phone);
        if (unbound != null) {
            if (playerMapper.bindCustomer(tenantId, storeId, unbound.id, customerId) != 1)
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "该玩家已被其他顾客绑定");
            unbound.customerId = customerId;
            if (name != null && !name.isBlank()) unbound.name = name;
            if (avatarUrl != null && !avatarUrl.isBlank()) unbound.avatarUrl = avatarUrl;
            playerMapper.updateById(unbound);
            ensureWallet(tenantId, storeId, unbound.id);
            ensureCustomerStore(tenantId, storeId, customerId, unbound.id, true);
            auditService.record("PLAYER_REGISTER_BIND", "PLAYER", unbound.id, 1, Map.of("customerId", customerId));
            return;
        }
        PlayerVO player = createInternal(tenantId, storeId, name, phone, avatarUrl, customerId);
        ensureCustomerStore(tenantId, storeId, customerId, player.id(), true);
    }

    /** Called after a verified customer login: only binds an existing unlinked player with the same phone. */
    @Transactional
    public void autoBindUnlinked(Long tenantId, Long storeId, CustomerEntity customer) {
        if (customer == null || customer.phone == null) return;
        if (playerMapper.findByCustomer(tenantId, storeId, customer.id) != null) return;
        PlayerEntity unbound = playerMapper.findUnboundByPhone(tenantId, storeId, customer.phone);
        if (unbound == null) return;
        if (playerMapper.bindCustomer(tenantId, storeId, unbound.id, customer.id) != 1) return;
        ensureWallet(tenantId, storeId, unbound.id);
        ensureCustomerStore(tenantId, storeId, customer.id, unbound.id, true);
        auditService.record("PLAYER_AUTO_BIND_CUSTOMER", "PLAYER", unbound.id, 2, Map.of("customerId", customer.id, "phone", customer.phone));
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

    public boolean hasPlayerForCustomer(Long tenantId, Long storeId, Long customerId) {
        return playerMapper.findByCustomer(tenantId, storeId, customerId) != null;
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
