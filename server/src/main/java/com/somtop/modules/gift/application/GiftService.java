package com.somtop.modules.gift.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.gift.api.dto.GiftDtos.*;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class GiftService {
    private final com.somtop.modules.identity.infrastructure.MembershipMapper memberships;
    private final JdbcTemplate jdbc;
    private final AssetService assetService;
    private final AuditService auditService;
    private final PlayerMapper playerMapper;
    private final ObjectMapper objectMapper;

    public GiftService(JdbcTemplate jdbc, AssetService assetService, AuditService auditService,
                       PlayerMapper playerMapper, ObjectMapper objectMapper,
                       com.somtop.modules.identity.infrastructure.MembershipMapper memberships) {
        this.memberships = memberships;
        this.jdbc = jdbc;
        this.assetService = assetService;
        this.auditService = auditService;
        this.playerMapper = playerMapper;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> listGifts() {
        List<Map<String, Object>> gifts = jdbc.queryForList("SELECT g.id,g.name,g.category,g.description,g.icon_url AS iconUrl,g.unit,g.status,g.choice_json AS choiceJson," +
                "(SELECT COUNT(DISTINCT v.player_id) FROM mk_gift_voucher v WHERE v.tenant_id=g.tenant_id AND v.store_id=g.store_id AND v.gift_id=g.id AND v.status=0 AND v.deleted_at IS NULL) AS holderCount," +
                "(SELECT COUNT(v.id) FROM mk_gift_voucher v WHERE v.tenant_id=g.tenant_id AND v.store_id=g.store_id AND v.gift_id=g.id AND v.status=0 AND v.deleted_at IS NULL) AS heldQuantity " +
                "FROM mk_gift g WHERE g.tenant_id=? AND g.store_id=? AND g.deleted_at IS NULL ORDER BY g.id", tenantId(), storeId());
        for (var g : gifts) {
            g.put("contents", contents(((Number) g.get("id")).longValue()));
            decodeChoices(g);
        }
        return gifts;
    }

    @Transactional
    public Map<String, Object> createGift(GiftRequest req) {
        String unit = req.unit() == null || req.unit().isBlank() ? "份" : req.unit().trim();
        long id = insert("INSERT INTO mk_gift(tenant_id,store_id,name,category,description,icon_url,unit,status,choice_json) VALUES(?,?,?,?,?,?,?,?,?)",
                tenantId(), storeId(), req.name(), req.category() == null ? "GENERAL" : req.category(),
                req.description(), req.iconUrl(), unit, req.status() == null ? 1 : req.status(), choiceJson(req));
        saveContents(id, req.contents());
        auditService.record("GIFT_CREATE", "GIFT", id, 1, Map.of("name", req.name()));
        return Map.of("id", id, "name", req.name());
    }

    @Transactional
    public void updateGift(Long id, GiftRequest req) {
        String unit = req.unit() == null || req.unit().isBlank() ? "份" : req.unit().trim();
        int n = jdbc.update("UPDATE mk_gift SET name=?,category=?,description=?,icon_url=?,unit=?,status=?,choice_json=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL",
                req.name(), req.category() == null ? "GENERAL" : req.category(), req.description(), req.iconUrl(), unit,
                req.status() == null ? 1 : req.status(), choiceJson(req), id, tenantId(), storeId());
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "礼包不存在");
        jdbc.update("DELETE FROM mk_gift_content WHERE tenant_id=? AND store_id=? AND gift_id=?", tenantId(), storeId(), id);
        saveContents(id, req.contents());
        auditService.record("GIFT_UPDATE", "GIFT", id, 1, Map.of("name", req.name()));
    }

    @Transactional
    public void updateStatus(Long id, GiftStatusRequest req) {
        int status = req.enabled() != null ? (req.enabled() ? 1 : 0) : (req.status() == null || req.status() == 0 ? 0 : 1);
        int n = jdbc.update("UPDATE mk_gift SET status=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL", status, id, tenantId(), storeId());
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "礼包不存在");
        auditService.record("GIFT_STATUS", "GIFT", id, 1, Map.of("status", status));
    }

    @Transactional
    public Map<String, Object> issue(String idemKey, IssueRequest req) {
        if (idemKey == null || idemKey.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id,code,gift_id AS giftId,player_id AS playerId,status,expire_at AS expireAt FROM mk_gift_voucher WHERE tenant_id=? AND store_id=? AND idempotency_key=?", tenantId(), storeId(), idemKey);
        if (!existing.isEmpty()) return new LinkedHashMap<>(existing.get(0));
        PlayerEntity player = playerMapper.findEntityBySid(tenantId(), storeId(), req.playerSid());
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        Map<String, Object> gift = jdbc.queryForMap("SELECT id,name,status FROM mk_gift WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL", req.giftId(), tenantId(), storeId());
        if (((Number) gift.get("status")).intValue() != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "礼包已停用");
        List<Map<String, Object>> contents = contents(req.giftId());
        if (contents.isEmpty()) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "礼包没有内容");
        int days = req.expireDays() == null ? 30 : req.expireDays();
        for (Map<String, Object> c : contents) {
            Object d = c.get("expireDays");
            if (d != null && ((Number) d).intValue() > 0) days = Math.max(days, ((Number) d).intValue());
        }
        LocalDateTime expire = LocalDateTime.now().plusDays(days);
        String code = GiftCodes.next(jdbc);
        String snapshot = json(contents);
        try {
            long id = insert("INSERT INTO mk_gift_voucher(tenant_id,store_id,player_id,gift_id,code,status,expire_at,source_biz_id,content_snapshot_json,idempotency_key) VALUES(?,?,?,?,?,0,?,?,?,?)",
                    tenantId(), storeId(), player.id, req.giftId(), code, Timestamp.valueOf(expire), req.remark(), snapshot, idemKey);
            auditService.record("GIFT_ISSUE", "GIFT_VOUCHER", id, 1, Map.of("playerId", player.id, "giftId", req.giftId()));
            return Map.of("id", id, "code", code, "giftId", req.giftId(), "playerId", player.id, "status", 0, "expireAt", expire.toString());
        } catch (DuplicateKeyException e) {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,code,gift_id AS giftId,player_id AS playerId,status,expire_at AS expireAt FROM mk_gift_voucher WHERE tenant_id=? AND store_id=? AND idempotency_key=?", tenantId(), storeId(), idemKey);
            return new LinkedHashMap<>(rows.get(0));
        }
    }

    public List<Map<String, Object>> vouchers(String playerSid, Integer status) {
        String sql = "SELECT v.id,v.code,v.gift_id AS giftId,g.name AS giftName,v.status,v.expire_at AS expireAt,v.source_biz_id AS sourceBizId,v.created_at AS createdAt " +
                "FROM mk_gift_voucher v JOIN mk_gift g ON g.id=v.gift_id JOIN as_player p ON p.id=v.player_id WHERE v.tenant_id=? AND v.store_id=? AND p.sid=? AND v.deleted_at IS NULL";
        List<Object> args = new ArrayList<>(List.of(tenantId(), storeId(), playerSid));
        if (status != null) { sql += " AND v.status=?"; args.add(status); }
        return jdbc.queryForList(sql + " ORDER BY v.id DESC", args.toArray());
    }

    public Map<String, Object> lookupVoucher(String code) {
        if (code == null || code.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入礼包码");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT v.id,v.code,v.status,v.gift_id AS giftId,v.content_snapshot_json AS contentSnapshotJson,v.expire_at AS expireAt,g.name AS giftName,g.status AS giftStatus,p.sid AS playerSid,p.name AS playerName " +
                "FROM mk_gift_voucher v JOIN mk_gift g ON g.id=v.gift_id AND g.tenant_id=v.tenant_id AND g.store_id=v.store_id " +
                "JOIN as_player p ON p.id=v.player_id AND p.tenant_id=v.tenant_id AND p.store_id=v.store_id " +
                "WHERE v.tenant_id=? AND v.store_id=? AND v.code=? AND v.deleted_at IS NULL LIMIT 1", tenantId(), storeId(), GiftCodes.normalize(code));
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "礼包码不存在");
        Map<String, Object> voucher = new LinkedHashMap<>(rows.get(0));
        Object expire = voucher.get("expireAt");
        boolean expired = expire instanceof Timestamp timestamp ? timestamp.toLocalDateTime().isBefore(LocalDateTime.now()) :
                expire instanceof LocalDateTime localTime && localTime.isBefore(LocalDateTime.now());
        List<Map<String, Object>> rewards = parseContents(voucher.remove("contentSnapshotJson"));
        if (rewards.isEmpty()) rewards = contents(((Number) voucher.get("giftId")).longValue());
        boolean stockAvailable = true;
        Map<Long, Integer> stockNeeded = new HashMap<>();
        for (Map<String, Object> reward : rewards) {
            if (!Set.of("PHYSICAL", "PRODUCT").contains(String.valueOf(reward.get("rewardType"))) || reward.get("rewardItemId") == null) continue;
            long itemId = ((Number) reward.get("rewardItemId")).longValue();
            int quantity = reward.get("quantity") == null ? 1 : ((Number) reward.get("quantity")).intValue();
            stockNeeded.merge(itemId, quantity, Integer::sum);
        }
        for (Map.Entry<Long, Integer> need : stockNeeded.entrySet()) {
            Integer stock = jdbc.queryForObject("SELECT COALESCE(MAX(stock),0) FROM mk_reward_product WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL", Integer.class,
                    need.getKey(), tenantId(), storeId());
            if (stock == null || stock < need.getValue()) { stockAvailable = false; break; }
        }
        voucher.put("stockAvailable", stockAvailable);
        voucher.put("redeemable", ((Number) voucher.get("status")).intValue() == 0 && !expired && stockAvailable);
        voucher.put("expired", expired);
        return voucher;
    }

    @Transactional
    public Map<String, Object> redeem(String idemKey, String code) {
        if (idemKey == null || idemKey.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        List<Map<String, Object>> done = jdbc.queryForList("SELECT r.voucher_id AS voucherId,v.code,v.status,v.gift_id AS giftId,g.name AS giftName FROM mk_gift_redeem r JOIN mk_gift_voucher v ON v.id=r.voucher_id JOIN mk_gift g ON g.id=v.gift_id WHERE r.tenant_id=? AND r.store_id=? AND r.idempotency_key=? LIMIT 1", tenantId(), storeId(), idemKey);
        if (!done.isEmpty()) return done.get(0);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT v.*,g.name AS giftName FROM mk_gift_voucher v JOIN mk_gift g ON g.id=v.gift_id WHERE v.code=? AND v.tenant_id=? AND v.store_id=? AND v.deleted_at IS NULL FOR UPDATE", GiftCodes.normalize(code), tenantId(), storeId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "礼包码不存在");
        Map<String, Object> v = rows.get(0);
        if (v.get("choice_json") != null) throw new BusinessException(ErrorCode.BUSINESS_ERROR,"请由店长按手机号选择礼品后核销");
        long voucherId = ((Number) v.get("id")).longValue();
        int status = ((Number) v.get("status")).intValue();
        if (status == 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "礼包已核销");
        if (status != 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "礼包已过期/作废");
        Object expireObj = v.get("expire_at");
        LocalDateTime expire = expireObj instanceof Timestamp ? ((Timestamp) expireObj).toLocalDateTime()
                : expireObj instanceof LocalDateTime ? (LocalDateTime) expireObj : null;
        if (expire != null && expire.isBefore(LocalDateTime.now())) {
            jdbc.update("UPDATE mk_gift_voucher SET status=2,updated_at=NOW(3) WHERE id=?", voucherId);
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "礼包已过期");
        }
        long playerId = ((Number) v.get("player_id")).longValue();
        List<Map<String, Object>> contents = parseContents(v.get("content_snapshot_json"));
        if (contents.isEmpty()) contents = contents(((Number) v.get("gift_id")).longValue());
        int index = 0;
        for (Map<String, Object> c : contents) {
            String type = String.valueOf(c.get("rewardType"));
            Object itemId = c.get("rewardItemId");
            int qty = c.get("quantity") == null ? 1 : ((Number) c.get("quantity")).intValue();
            Integer expireDays = c.get("expireDays") == null ? null : ((Number) c.get("expireDays")).intValue();
            long contentId = c.get("contentId") == null ? 0 : ((Number) c.get("contentId")).longValue();
            if (itemId != null && ("GAME_CARD".equals(type) || "TICKET".equals(type) || "DRINK_CARD".equals(type) || "PACKAGE".equals(type))) {
                assetService.grantItemForBiz(tenantId(), storeId(), playerId, ((Number) itemId).longValue(), qty,
                        "GIFT_REDEEM", "VOUCHER-" + voucherId, idemKey + ":" + index + ":" + contentId, "礼包核销", expireDays);
            } else if (itemId != null && ("PHYSICAL".equals(type) || "PRODUCT".equals(type))) {
                List<Map<String, Object>> products = jdbc.queryForList("SELECT stock FROM mk_reward_product WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL", ((Number) itemId).longValue(), tenantId(), storeId());
                if (products.isEmpty()) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "实物库存不足或奖励不存在");
                int stockBefore = ((Number) products.get(0).get("stock")).intValue();
                int updated = jdbc.update("UPDATE mk_reward_product SET stock=stock-?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=? AND stock>=? AND deleted_at IS NULL",
                        qty, ((Number) itemId).longValue(), tenantId(), storeId(), qty);
                if (updated == 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "实物库存不足或奖励不存在");
                jdbc.update("INSERT INTO mk_reward_product_log(tenant_id,store_id,product_id,stock_before,change_qty,stock_after,operation_type,biz_id,operator_id,remark) VALUES(?,?,?,?,?,?,?,?,?,?)",
                        tenantId(), storeId(), ((Number) itemId).longValue(), stockBefore, -qty, stockBefore - qty, "REDEEM", "VOUCHER-" + voucherId, TenantContext.userId(), "礼包核销出库");
            }
            insert("INSERT INTO mk_gift_redeem(tenant_id,store_id,voucher_id,content_id,quantity,operator_id,redeemed_at,idempotency_key) VALUES(?,?,?,?,?,?,NOW(3),?)",
                    tenantId(), storeId(), voucherId, contentId, qty, TenantContext.userId(), index == 0 ? idemKey : null);
            index++;
        }
        jdbc.update("UPDATE mk_gift_voucher SET status=1,updated_at=NOW(3) WHERE id=?", voucherId);
        auditService.record("GIFT_REDEEM", "GIFT_VOUCHER", voucherId, 2, Map.of("code", code));
        return Map.of("voucherId", voucherId, "code", code, "status", 1, "giftName", v.get("giftName"));
    }

    public List<Map<String, Object>> rewardProducts() {
        return jdbc.queryForList("SELECT id,name,unit,stock,allow_redeem AS allowRedeem,status FROM mk_reward_product WHERE tenant_id=? AND store_id=? AND deleted_at IS NULL ORDER BY id", tenantId(), storeId());
    }

    @Transactional
    public Map<String, Object> createRewardProduct(RewardProductRequest req) {
        String name = req.name().trim();
        String unit = req.unit() == null || req.unit().isBlank() ? "件" : req.unit().trim();
        int stock = req.stock() == null ? 0 : req.stock();
        if (stock < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "库存不能小于 0");
        int allowRedeem = req.allowRedeem() == null || req.allowRedeem() != 0 ? 1 : 0;
        int status = req.status() == null || req.status() != 0 ? 1 : 0;
        long id = insert("INSERT INTO mk_reward_product(tenant_id,store_id,name,unit,stock,allow_redeem,status) VALUES(?,?,?,?,?,?,?)",
                tenantId(), storeId(), name, unit, stock, allowRedeem, status);
        auditService.record("REWARD_PRODUCT_CREATE", "REWARD_PRODUCT", id, 1, Map.of("name", name, "stock", stock, "unit", unit));
        return Map.of("id", id, "name", name);
    }

    @Transactional
    public void updateRewardProduct(Long id, RewardProductRequest req) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,name,unit,stock,allow_redeem AS allowRedeem,status FROM mk_reward_product WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL FOR UPDATE", id, tenantId(), storeId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "奖励物品不存在");
        Map<String, Object> old = rows.get(0);
        String name = req.name().trim();
        String oldUnit = old.get("unit") == null ? "件" : String.valueOf(old.get("unit"));
        String unit = req.unit() == null || req.unit().isBlank() ? oldUnit : req.unit().trim();
        int oldStock = ((Number) old.get("stock")).intValue();
        int stock = req.stock() == null ? oldStock : req.stock();
        if (stock < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "库存不能小于 0");
        int allowRedeem = req.allowRedeem() == null ? ((Number) old.get("allowRedeem")).intValue() : (req.allowRedeem() != 0 ? 1 : 0);
        int status = req.status() == null ? ((Number) old.get("status")).intValue() : (req.status() != 0 ? 1 : 0);
        int n = jdbc.update("UPDATE mk_reward_product SET name=?,unit=?,stock=?,allow_redeem=?,status=?,updated_at=NOW(3) WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL",
                name, unit, stock, allowRedeem, status, id, tenantId(), storeId());
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "奖励物品不存在");
        if (stock != oldStock) {
            jdbc.update("INSERT INTO mk_reward_product_log(tenant_id,store_id,product_id,stock_before,change_qty,stock_after,operation_type,biz_id,operator_id,remark) VALUES(?,?,?,?,?,?,?,?,?,?)",
                    tenantId(), storeId(), id, oldStock, stock - oldStock, stock, "ADJUST", "ADMIN-EDIT", TenantContext.userId(), "后台编辑奖励物品库存");
        }
        auditService.record("REWARD_PRODUCT_UPDATE", "REWARD_PRODUCT", id, 1, Map.of("name", name, "stock", stock, "unit", unit));
    }

    public List<Map<String, Object>> customerVouchers(Long customerId) {
        PlayerEntity player = playerMapper.findByCustomer(tenantId(), storeId(), customerId);
        if (player == null) return List.of();
        var rows = jdbc.queryForList("SELECT v.id,v.code,v.gift_id AS giftId,g.name AS giftName,v.status,v.choice_json AS choiceJson,v.selected_json AS selectedJson,v.expire_at AS expireAt,v.created_at AS createdAt " +
                "FROM mk_gift_voucher v JOIN mk_gift g ON g.id=v.gift_id WHERE v.tenant_id=? AND v.store_id=? AND v.player_id=? AND v.deleted_at IS NULL ORDER BY v.id DESC", tenantId(), storeId(), player.id);
        rows.forEach(this::decodeChoices);
        return rows;
    }


    public Map<String, Object> holdings(int page, int pageSize, String playerSid, Long giftId, Integer status) {
        int p = Math.max(1, page), size = Math.min(100, Math.max(1, pageSize));
        StringBuilder where = new StringBuilder(" WHERE v.tenant_id=? AND v.store_id=? AND v.deleted_at IS NULL ");
        List<Object> args = new ArrayList<>(List.of(tenantId(), storeId()));
        if (playerSid != null && !playerSid.isBlank()) { where.append(" AND p.sid=? "); args.add(playerSid); }
        if (giftId != null) { where.append(" AND v.gift_id=? "); args.add(giftId); }
        if (status != null) { where.append(" AND v.status=? "); args.add(status); }
        String base = "FROM mk_gift_voucher v JOIN mk_gift g ON g.id=v.gift_id JOIN as_player p ON p.id=v.player_id " + where;
        Long total = jdbc.queryForObject("SELECT COUNT(DISTINCT CONCAT(p.id,':',g.id)) " + base, Long.class, args.toArray());
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT p.id AS playerId,p.sid,p.name AS playerName,g.id AS giftId,g.name AS giftName,g.unit," +
                "SUM(CASE WHEN v.status=0 THEN 1 ELSE 0 END) AS activeQuantity," +
                "SUM(CASE WHEN v.status=1 THEN 1 ELSE 0 END) AS openedQuantity," +
                "SUM(CASE WHEN v.status=2 THEN 1 ELSE 0 END) AS expiredQuantity," +
                "SUM(CASE WHEN v.status=3 THEN 1 ELSE 0 END) AS voidedQuantity," +
                "COUNT(v.id) AS totalQuantity,MIN(v.created_at) AS firstAt,MAX(v.expire_at) AS expireAt " +
                base + " GROUP BY p.id,p.sid,p.name,g.id,g.name,g.unit ORDER BY MAX(v.id) DESC LIMIT ?,?",
                append(args, (p - 1) * size, size).toArray());
        return Map.of("rows", rows, "total", total == null ? 0 : total, "page", p, "pageSize", size);
    }

    public Map<String, Object> records(int page, int pageSize, String playerSid, Long giftId, String action, String from, String to) {
        int p = Math.max(1, page), size = Math.min(100, Math.max(1, pageSize));
        StringBuilder filter = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if (playerSid != null && !playerSid.isBlank()) { filter.append(" AND p.sid=? "); args.add(playerSid); }
        if (giftId != null) { filter.append(" AND g.id=? "); args.add(giftId); }
        if (action != null && !action.isBlank()) { filter.append(" AND x.action=? "); args.add(action); }
        if (from != null && !from.isBlank()) { filter.append(" AND x.createdAt>=? "); args.add(from + " 00:00:00"); }
        if (to != null && !to.isBlank()) { filter.append(" AND x.createdAt<=? "); args.add(to + " 23:59:59"); }
        String sql = "SELECT x.* FROM (" +
                "SELECT v.id AS recordId,p.sid,p.name AS playerName,g.id AS giftId,g.name AS giftName,g.unit,'获得' AS action,1 AS quantity,v.status,v.expire_at AS expireAt,v.created_at AS createdAt,u.nickname AS operatorName,'礼包发放' AS remark " +
                "FROM mk_gift_voucher v JOIN mk_gift g ON g.id=v.gift_id JOIN as_player p ON p.id=v.player_id LEFT JOIN id_user u ON u.id=v.created_by WHERE v.tenant_id=? AND v.store_id=? AND v.deleted_at IS NULL " +
                "UNION ALL " +
                "SELECT r.id AS recordId,p.sid,p.name AS playerName,g.id AS giftId,g.name AS giftName,g.unit,'核销' AS action,-r.quantity AS quantity,v.status,v.expire_at AS expireAt,r.redeemed_at AS createdAt,u.nickname AS operatorName,'礼包核销' AS remark " +
                "FROM mk_gift_redeem r JOIN mk_gift_voucher v ON v.id=r.voucher_id JOIN mk_gift g ON g.id=v.gift_id JOIN as_player p ON p.id=v.player_id LEFT JOIN id_user u ON u.id=r.operator_id WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL" +
                ") x WHERE 1=1 " + filter + " ORDER BY x.createdAt DESC LIMIT ?,?";
        List<Object> all = new ArrayList<>(List.of(tenantId(), storeId(), tenantId(), storeId()));
        all.addAll(args); all.add((p - 1) * size); all.add(size);
        List<Map<String, Object>> rows = jdbc.queryForList(sql, all.toArray());
        String countSql = "SELECT COUNT(1) FROM (" +
                "SELECT v.id AS recordId,p.sid,g.id AS giftId,'获得' AS action,v.created_at AS createdAt FROM mk_gift_voucher v JOIN mk_gift g ON g.id=v.gift_id JOIN as_player p ON p.id=v.player_id WHERE v.tenant_id=? AND v.store_id=? AND v.deleted_at IS NULL " +
                "UNION ALL SELECT r.id,p.sid,g.id,'核销',r.redeemed_at FROM mk_gift_redeem r JOIN mk_gift_voucher v ON v.id=r.voucher_id JOIN mk_gift g ON g.id=v.gift_id JOIN as_player p ON p.id=v.player_id WHERE r.tenant_id=? AND r.store_id=? AND r.deleted_at IS NULL) x WHERE 1=1 " + filter;
        List<Object> countArgs = new ArrayList<>(List.of(tenantId(), storeId(), tenantId(), storeId())); countArgs.addAll(args);
        Long total = jdbc.queryForObject(countSql, Long.class, countArgs.toArray());
        return Map.of("rows", rows, "total", total == null ? 0 : total, "page", p, "pageSize", size);
    }

    private List<Object> append(List<Object> src, Object... extra) {
        List<Object> list = new ArrayList<>(src); Collections.addAll(list, extra); return list;
    }

    private List<Map<String, Object>> contents(Long giftId) {
        return jdbc.queryForList("SELECT id AS contentId,reward_type AS rewardType,reward_item_id AS rewardItemId,quantity,expire_days AS expireDays FROM mk_gift_content WHERE tenant_id=? AND store_id=? AND gift_id=? AND deleted_at IS NULL ORDER BY id", tenantId(), storeId(), giftId);
    }

    private void saveContents(Long giftId, List<GiftContentRequest> contents) {
        if (contents == null) return;
        for (GiftContentRequest c : contents) {
            if (c.rewardType() == null || c.rewardType().isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "奖励类型不能为空");
            String type = c.rewardType().trim().toUpperCase();
            if (!Set.of("GAME_CARD", "DRINK_CARD", "PHYSICAL").contains(type)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "礼包奖励仅支持游戏卡、酒卡或实物");
            }
            if (c.rewardItemId() == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择奖励物品");
            if (c.quantity() == null || c.quantity() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "数量必须大于 0");
            if (c.expireDays() != null && c.expireDays() < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "有效天数不能小于 0");
            if ("PHYSICAL".equals(type)) {
                Integer count = jdbc.queryForObject("SELECT COUNT(1) FROM mk_reward_product WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL",
                        Integer.class, c.rewardItemId(), tenantId(), storeId());
                if (count == null || count == 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "实物奖励不存在");
            } else {
                Integer count = jdbc.queryForObject("SELECT COUNT(1) FROM it_item WHERE id=? AND tenant_id=? AND store_id=? AND item_type=? AND deleted_at IS NULL",
                        Integer.class, c.rewardItemId(), tenantId(), storeId(), type);
                if (count == null || count == 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "奖励物品类型不匹配或不存在");
            }
            insert("INSERT INTO mk_gift_content(tenant_id,store_id,gift_id,reward_type,reward_item_id,quantity,expire_days) VALUES(?,?,?,?,?,?,?)",
                    tenantId(), storeId(), giftId, type, c.rewardItemId(), c.quantity(), c.expireDays());
        }
    }

    private List<Map<String, Object>> parseContents(Object snapshot) {
        if (snapshot == null) return List.of();
        try {
            return objectMapper.readValue(String.valueOf(snapshot), new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) { return List.of(); }
    }

    private String choiceJson(GiftRequest req) {
        ChoiceRule rule = req.choice();
        if (rule == null) return null;
        if (req.contents() != null && !req.contents().isEmpty())
            throw new BusinessException(ErrorCode.BAD_REQUEST, "自选礼包请只填写礼品选项");
        var options = rule.options() == null ? List.<String>of() :
                rule.options().stream().map(s -> s == null ? "" : s.trim()).toList();
        int count = rule.count() == null ? 1 : rule.count();
        if (count < 1 || count > options.size() || options.stream().anyMatch(String::isBlank)
                || new HashSet<>(options).size() != options.size())
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写不重复的礼品名称，并检查可选件数");
        return json(new ChoiceRule(count, options));
    }

    private void decodeChoices(Map<String,Object> row) {
        try {
            Object choice = row.remove("choiceJson"), selected = row.remove("selectedJson");
            if (choice != null) row.put("choice", objectMapper.readTree(choice.toString()));
            if (selected != null) row.put("selected", objectMapper.readTree(selected.toString()));
        } catch (Exception e) { throw new IllegalStateException("礼包内容无法读取", e); }
    }

    private void requireManager() {
        if (!Set.of("admin", "dealer").contains(TenantContext.audience()) ||
                memberships.listByUser(tenantId(), TenantContext.userId()).stream().noneMatch(
                        r -> Objects.equals(r.storeId, storeId()) && ("MANAGER".equals(r.roleKey) || "OWNER".equals(r.roleKey))))
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅本店店长可核销自选礼包");
    }

    public List<Map<String,Object>> pendingByPhone(String phone) {
        requireManager();
        if (phone == null || !phone.matches("[0-9]{11}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入完整手机号");
        var rows = jdbc.queryForList("SELECT v.code,v.choice_json AS choiceJson,p.name AS playerName,p.sid " +
                "FROM mk_gift_voucher v JOIN as_player p ON p.id=v.player_id AND p.store_id=v.store_id AND p.tenant_id=v.tenant_id " +
                "WHERE v.tenant_id=? AND v.store_id=? AND p.phone=? AND p.deleted_at IS NULL AND v.deleted_at IS NULL " +
                "AND v.choice_json IS NOT NULL AND v.status=0 AND (v.expire_at IS NULL OR v.expire_at>NOW()) ORDER BY v.id DESC",
                tenantId(), storeId(), phone);
        rows.forEach(this::decodeChoices);
        return rows;
    }

    @Transactional
    public void redeemChoice(String code, ChoiceRedemption req) {
        requireManager();
        var rows = jdbc.queryForList("SELECT id,status,choice_json AS choiceJson FROM mk_gift_voucher " +
                "WHERE tenant_id=? AND store_id=? AND code=? AND deleted_at IS NULL AND choice_json IS NOT NULL " +
                "AND (expire_at IS NULL OR expire_at>NOW()) FOR UPDATE", tenantId(), storeId(), GiftCodes.normalize(code));
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "未找到有效的自选礼包");
        var row = rows.get(0);
        if (((Number)row.get("status")).intValue()!=0) throw new BusinessException(ErrorCode.BUSINESS_ERROR,"礼包已核销或不可用");
        decodeChoices(row);
        var choice = (com.fasterxml.jackson.databind.JsonNode)row.get("choice");
        Set<String> options = new HashSet<>();
        choice.path("options").forEach(o -> options.add(o.asText()));
        var selected = req.selected();
        if (selected == null || selected.size()!=choice.path("count").asInt() ||
                new HashSet<>(selected).size()!=selected.size() || !options.containsAll(selected))
            throw new BusinessException(ErrorCode.BAD_REQUEST,"请按礼包规定件数选择不同礼品");
        long id = ((Number)row.get("id")).longValue();
        jdbc.update("UPDATE mk_gift_voucher SET status=1,selected_json=?,updated_by=? WHERE id=?", json(selected), TenantContext.userId(), id);
        jdbc.update("INSERT INTO mk_gift_redeem(tenant_id,store_id,voucher_id,content_id,quantity,operator_id,redeemed_at) VALUES(?,?,?,0,1,?,NOW(3))",
                tenantId(),storeId(),id,TenantContext.userId());
        auditService.record("GIFT_REDEEM","GIFT_VOUCHER",id,2,Map.of("selected",selected));
    }

    private String json(Object value) {
        try { return objectMapper.writeValueAsString(value); } catch (Exception e) { throw new IllegalStateException("礼包数据序列化失败", e); }
    }

    private long tenantId() { return TenantContext.tenantId(); }
    private long storeId() { return TenantContext.storeId(); }

    private long insert(String sql, Object... args) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps;
        }, kh);
        return Objects.requireNonNull(kh.getKey()).longValue();
    }
}
