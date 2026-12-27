package com.somtop.modules.platform.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.platform.api.dto.PlatformDtos.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class PlatformAdminService {
    private static final Set<String> FEATURES = Set.of("RANK", "GIFT", "GROUP_BUY", "ONLINE_PAY");
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final PasswordEncoder passwordEncoder;
    private final PlatformAuditService auditService;

    public PlatformAdminService(JdbcTemplate jdbc, ObjectMapper objectMapper, PasswordEncoder passwordEncoder,
                                PlatformAuditService auditService) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public Map<String, Object> dashboard() {
        long tenants = count("SELECT COUNT(1) FROM tn_tenant WHERE deleted_at IS NULL");
        long stores = count("SELECT COUNT(1) FROM tn_store WHERE deleted_at IS NULL");
        long activeStores = count("SELECT COUNT(1) FROM tn_store WHERE deleted_at IS NULL AND status=1");
        long expiring = count("SELECT COUNT(1) FROM pf_subscription WHERE status=1 AND end_at BETWEEN CURDATE() AND DATE_ADD(CURDATE(), INTERVAL 30 DAY)");
        return Map.of("tenantCount", tenants, "storeCount", stores, "activeStoreCount", activeStores, "expiringCount", expiring);
    }

    public List<Map<String, Object>> tenants() {
        return jdbc.queryForList("SELECT t.id,t.code,t.name,t.brand_name AS brandName,t.contact_name AS contactName,t.contact_phone AS contactPhone," +
                "t.status,t.expire_at AS expireAt,p.name AS planName," +
                "(SELECT COUNT(1) FROM tn_store s WHERE s.tenant_id=t.id AND s.deleted_at IS NULL) AS storeCount " +
                "FROM tn_tenant t LEFT JOIN pf_plan p ON p.id=t.plan_id WHERE t.deleted_at IS NULL ORDER BY t.id DESC");
    }

    @Transactional
    public Map<String, Object> createTenant(TenantRequest req) {
        validateTenant(req.code(), req.name());
        Plan plan = requirePlan(req.planId());
        LocalDate expire = req.expireAt() == null ? LocalDate.now().plusYears(1) : req.expireAt();
        long id = insert("INSERT INTO tn_tenant(name,brand_name,code,contact_name,contact_phone,plan_id,status,expire_at) VALUES(?,?,?,?,?,?,?,?)",
                req.name(), req.name(), req.code(), req.contactName(), req.contactPhone(), plan.id, req.status() == null ? 1 : req.status(), expire);
        auditService.record(1L, "TENANT_CREATE", "TENANT", id, Map.of("code", req.code(), "name", req.name()));
        return Map.of("id", id, "code", req.code(), "name", req.name(), "brandName", req.name(), "status", req.status() == null ? 1 : req.status(), "expireAt", expire.toString());
    }

    public void updateTenantStatus(Long id, Integer status) {
        if (status == null || status < 0 || status > 1) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法状态");
        int n = jdbc.update("UPDATE tn_tenant SET status=?, updated_at=NOW(3) WHERE id=? AND deleted_at IS NULL", status, id);
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "租户不存在");
        auditService.record(1L, "TENANT_STATUS", "TENANT", id, Map.of("status", status));
    }

    public void updateTenantBranding(Long id, String brandName) {
        if (brandName == null || brandName.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "品牌文案不能为空");
        String value = brandName.trim();
        if (value.length() > 80) throw new BusinessException(ErrorCode.BAD_REQUEST, "品牌文案不能超过 80 个字符");
        int n = jdbc.update("UPDATE tn_tenant SET brand_name=?, updated_at=NOW(3) WHERE id=? AND deleted_at IS NULL", value, id);
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "租户不存在");
        auditService.record(1L, "TENANT_BRANDING", "TENANT", id, Map.of("brandName", value));
    }

    public List<Map<String, Object>> stores(Long tenantId) {
        String sql = "SELECT s.id,s.tenant_id AS tenantId,t.name AS tenantName,s.name,s.address,s.status," +
                "COALESCE(ps.onboarding_status,'DRAFT') AS onboardingStatus,p.name AS planName " +
                "FROM tn_store s JOIN tn_tenant t ON t.id=s.tenant_id LEFT JOIN pf_store ps ON ps.store_id=s.id " +
                "LEFT JOIN pf_plan p ON p.id=t.plan_id WHERE s.deleted_at IS NULL";
        if (tenantId == null) return jdbc.queryForList(sql + " ORDER BY s.id DESC");
        return jdbc.queryForList(sql + " AND s.tenant_id=? ORDER BY s.id DESC", tenantId);
    }

    public void updateStoreStatus(Long id, Integer status) {
        if (status == null || status < 0 || status > 2) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法状态");
        int n = jdbc.update("UPDATE tn_store SET status=?, updated_at=NOW(3) WHERE id=? AND deleted_at IS NULL", status, id);
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "门店不存在");
        jdbc.update("UPDATE pf_store SET status=?, updated_at=NOW(3) WHERE store_id=?", status, id);
        auditService.record(1L, "STORE_STATUS", "STORE", id, Map.of("status", status));
    }

    public List<Map<String, Object>> plans() {
        return jdbc.queryForList("SELECT id,name,store_limit AS storeLimit,staff_limit AS staffLimit,price_cent AS priceCent,features_json AS features,status " +
                "FROM pf_plan WHERE deleted_at IS NULL ORDER BY id");
    }

    @Transactional
    public Map<String, Object> createPlan(PlanRequest req) {
        if (req.priceCent() != null && req.priceCent() < 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "价格不能为负");
        long id = insert("INSERT INTO pf_plan(name,store_limit,staff_limit,price_cent,features_json,status) VALUES(?,?,?,?,?,?)",
                req.name(), req.storeLimit() == null ? 1 : req.storeLimit(), req.staffLimit() == null ? 50 : req.staffLimit(),
                req.priceCent() == null ? 0 : req.priceCent(), json(req.features()), req.status() == null ? 1 : req.status());
        auditService.record(1L, "PLAN_CREATE", "PLAN", id, Map.of("name", req.name()));
        return Map.of("id", id, "name", req.name());
    }

    public void updatePlan(Long id, PlanRequest req) {
        int n = jdbc.update("UPDATE pf_plan SET name=?,store_limit=?,staff_limit=?,price_cent=?,features_json=?,status=?,updated_at=NOW(3) WHERE id=? AND deleted_at IS NULL",
                req.name(), req.storeLimit() == null ? 1 : req.storeLimit(), req.staffLimit() == null ? 50 : req.staffLimit(),
                req.priceCent() == null ? 0 : req.priceCent(), json(req.features()), req.status() == null ? 1 : req.status(), id);
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "套餐不存在");
        auditService.record(1L, "PLAN_UPDATE", "PLAN", id, Map.of("name", req.name()));
    }

    public List<Map<String, Object>> subscriptions() {
        return jdbc.queryForList("SELECT s.id,s.tenant_id AS tenantId,t.name AS tenantName,s.plan_id AS planId,p.name AS planName," +
                "s.start_at AS startAt,s.end_at AS endAt,s.status FROM pf_subscription s " +
                "JOIN tn_tenant t ON t.id=s.tenant_id LEFT JOIN pf_plan p ON p.id=s.plan_id WHERE s.deleted_at IS NULL ORDER BY s.id DESC");
    }

    @Transactional
    public Map<String, Object> createSubscription(SubscriptionRequest req) {
        Plan plan = requirePlan(req.planId());
        LocalDate start = req.startAt() == null ? LocalDate.now() : req.startAt();
        LocalDate end = req.endAt() == null ? start.plusYears(1) : req.endAt();
        long id = insert("INSERT INTO pf_subscription(tenant_id,plan_id,start_at,end_at,status) VALUES(?,?,?,?,1)",
                req.tenantId(), plan.id, start, end);
        jdbc.update("UPDATE tn_tenant SET plan_id=?, expire_at=? WHERE id=?", plan.id, end, req.tenantId());
        auditService.record(1L, "SUBSCRIPTION_CREATE", "TENANT", req.tenantId(), Map.of("planId", plan.id));
        return Map.of("id", id, "tenantId", req.tenantId(), "planId", plan.id, "startAt", start.toString(), "endAt", end.toString());
    }

    public List<Map<String, Object>> bills() {
        return jdbc.queryForList("SELECT b.id,b.tenant_id AS tenantId,t.name AS tenantName,b.period,b.amount_cent AS amountCent,b.status," +
                "b.method,b.paid_at AS paidAt FROM pf_billing b JOIN tn_tenant t ON t.id=b.tenant_id WHERE b.deleted_at IS NULL ORDER BY b.id DESC");
    }

    @Transactional
    public Map<String, Object> createBill(BillingRequest req) {
        long id = insert("INSERT INTO pf_billing(tenant_id,period,amount_cent,status) VALUES(?,?,?,0)",
                req.tenantId(), req.period(), req.amountCent());
        auditService.record(1L, "BILLING_CREATE", "TENANT", req.tenantId(), Map.of("period", req.period(), "amountCent", req.amountCent()));
        return Map.of("id", id, "tenantId", req.tenantId(), "period", req.period(), "amountCent", req.amountCent(), "status", 0);
    }

    @Transactional
    public void payBill(Long id, String method) {
        int n = jdbc.update("UPDATE pf_billing SET status=1,method=?,paid_at=NOW(3),updated_at=NOW(3) WHERE id=? AND status=0 AND deleted_at IS NULL", method, id);
        if (n == 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "账单不存在或已处理");
        auditService.record(1L, "BILLING_PAY", "BILLING", id, Map.of("method", method));
    }

    public List<Map<String, Object>> features(Long tenantId, Long storeId) {
        String sql = "SELECT f.id,f.tenant_id AS tenantId,t.name AS tenantName,f.store_id AS storeId,s.name AS storeName," +
                "f.feature_key AS featureKey,f.enabled,f.granted_by AS grantedBy FROM pf_feature_grant f " +
                "JOIN tn_tenant t ON t.id=f.tenant_id JOIN tn_store s ON s.id=f.store_id WHERE f.deleted_at IS NULL";
        List<Object> args = new ArrayList<>();
        if (tenantId != null) { sql += " AND f.tenant_id=?"; args.add(tenantId); }
        if (storeId != null) { sql += " AND f.store_id=?"; args.add(storeId); }
        return jdbc.queryForList(sql + " ORDER BY f.tenant_id,f.store_id,f.feature_key", args.toArray());
    }

    @Transactional
    public void grantFeature(FeatureRequest req) {
        if (!FEATURES.contains(req.featureKey())) throw new BusinessException(ErrorCode.BAD_REQUEST, "未知功能");
        jdbc.update("INSERT INTO pf_feature_grant(tenant_id,store_id,feature_key,enabled,granted_by) VALUES(?,?,?,?,?) " +
                "ON DUPLICATE KEY UPDATE enabled=VALUES(enabled),granted_by=VALUES(granted_by),updated_at=NOW(3)",
                req.tenantId(), req.storeId(), req.featureKey(), Boolean.TRUE.equals(req.enabled()) ? 1 : 0, 1L);
        jdbc.update("INSERT INTO tn_store_feature(tenant_id,store_id,feature_key,enabled,granted_at,granted_by) VALUES(?,?,?,?,NOW(3),?) " +
                "ON DUPLICATE KEY UPDATE enabled=VALUES(enabled),granted_at=VALUES(granted_at),granted_by=VALUES(granted_by),updated_at=NOW(3)",
                req.tenantId(), req.storeId(), req.featureKey(), Boolean.TRUE.equals(req.enabled()) ? 1 : 0, 1L);
        auditService.record(1L, "FEATURE_GRANT", "STORE", req.storeId(), Map.of("feature", req.featureKey(), "enabled", req.enabled()));
    }

    public List<Map<String, Object>> templates() {
        return jdbc.queryForList("SELECT id,type,name,template_version AS version,payload_json AS payload,status FROM pf_template WHERE deleted_at IS NULL ORDER BY id");
    }

    @Transactional
    public Map<String, Object> createTemplate(TemplateRequest req) {
        long id = insert("INSERT INTO pf_template(type,name,template_version,payload_json,status) VALUES(?,?,1,?,?)",
                req.type(), req.name(), json(req.payload()), req.status() == null ? 1 : req.status());
        auditService.record(1L, "TEMPLATE_CREATE", "TEMPLATE", id, Map.of("type", req.type(), "name", req.name()));
        return Map.of("id", id, "type", req.type(), "name", req.name());
    }

    public void updateTemplate(Long id, TemplateRequest req) {
        int n = jdbc.update("UPDATE pf_template SET type=?,name=?,payload_json=?,status=?,template_version=template_version+1,updated_at=NOW(3) WHERE id=? AND deleted_at IS NULL",
                req.type(), req.name(), json(req.payload()), req.status() == null ? 1 : req.status(), id);
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "模板不存在");
        auditService.record(1L, "TEMPLATE_UPDATE", "TEMPLATE", id, Map.of("name", req.name()));
    }

    public Map<String, Object> validateOnboarding(OnboardingRequest req) {
        List<String> errors = new ArrayList<>();
        if (req.tenantCode() == null || !req.tenantCode().matches("[a-z0-9-]{3,40}")) errors.add("租户码需为 3–40 位小写字母/数字/中划线");
        if (count("SELECT COUNT(1) FROM tn_tenant WHERE code=? AND deleted_at IS NULL", req.tenantCode()) > 0) errors.add("租户码已存在");
        if (count("SELECT COUNT(1) FROM tn_tenant WHERE name=? AND deleted_at IS NULL", req.tenantName()) > 0) errors.add("租户名称已存在");
        Plan plan = null;
        try { plan = requirePlan(req.planId()); } catch (BusinessException e) { errors.add(e.getMessage()); }
        if (req.ownerPassword() == null || req.ownerPassword().length() < 8) errors.add("老板密码至少 8 位");
        if (req.storeName() == null || req.storeName().isBlank()) errors.add("门店名称不能为空");
        if (req.featureKeys() != null) for (String f : req.featureKeys()) if (!FEATURES.contains(f)) errors.add("未知功能：" + f);
        return Map.of("valid", errors.isEmpty(), "errors", errors, "plan", plan == null ? Map.of() : Map.of("id", plan.id, "name", plan.name(), "storeLimit", plan.storeLimit));
    }

    @Transactional
    public OnboardingResult commitOnboarding(OnboardingRequest req, String idemKey) {
        if (idemKey == null || idemKey.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        Map<String, Object> existing = existingOnboarding(idemKey);
        if (existing != null) return toResult(existing);
        Map<String, Object> validation = validateOnboarding(req);
        if (!Boolean.TRUE.equals(validation.get("valid"))) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, String.join("；", (List<String>) validation.get("errors")));
        }
        Plan plan = requirePlan(req.planId());
        LocalDate expire = req.expireAt() == null ? LocalDate.now().plusYears(1) : req.expireAt();

        long tenantId = insert("INSERT INTO tn_tenant(name,brand_name,code,contact_name,contact_phone,plan_id,status,expire_at) VALUES(?,?,?,?,?,?,1,?)",
                req.tenantName(), req.tenantName(), req.tenantCode(), req.contactName(), req.contactPhone(), plan.id, expire);
        long storeId = insert("INSERT INTO tn_store(tenant_id,name,address,status) VALUES(?,?,?,2)",
                tenantId, req.storeName(), req.storeAddress());
        OwnerCreation owner = cloneRolesAndCreateOwner(tenantId, storeId, req);
        insert("INSERT INTO pf_store(tenant_id,store_id,name,status,onboarding_status,onboarded_by) VALUES(?,?,?,2,'DONE',1)",
                tenantId, storeId, req.storeName());
        insert("INSERT INTO pf_subscription(tenant_id,plan_id,start_at,end_at,status) VALUES(?,?,?,?,1)",
                tenantId, plan.id, LocalDate.now(), expire);
        insert("INSERT INTO pf_billing(tenant_id,period,amount_cent,status) VALUES(?,?,?,0)",
                tenantId, LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM")), plan.priceCent);
        List<String> features = req.featureKeys() == null ? List.of() : req.featureKeys();
        for (String feature : features) {
            jdbc.update("INSERT INTO pf_feature_grant(tenant_id,store_id,feature_key,enabled,granted_by) VALUES(?,?,?,1,1)", tenantId, storeId, feature);
            jdbc.update("INSERT INTO tn_store_feature(tenant_id,store_id,feature_key,enabled,granted_at,granted_by) VALUES(?,?,?,1,NOW(3),1)", tenantId, storeId, feature);
        }
        String payload = json(objectMapper.valueToTree(Map.of("tenantCode", req.tenantCode(), "storeName", req.storeName(),
                "ownerUsername", req.ownerUsername(), "ownerUserId", owner.userId(), "planId", plan.id,
                "templateIds", req.templateIds() == null ? List.of() : req.templateIds())));
        long onboardingId = insert("INSERT INTO pf_onboarding(tenant_id,store_id,step,status,operator_id,payload_json,idempotency_key) VALUES(?,?,6,'DONE',1,?,?)",
                tenantId, storeId, payload, idemKey);
        auditService.record(1L, "ONBOARDING_COMMIT", "TENANT", tenantId,
                Map.of("storeId", storeId, "ownerUserId", owner.userId(), "ownerRoleId", owner.ownerRoleId(),
                        "onboardingId", onboardingId, "idempotencyKey", idemKey));
        return new OnboardingResult(tenantId, storeId, owner.userId(), req.tenantCode(), req.storeName(), req.ownerUsername());
    }

    private OwnerCreation cloneRolesAndCreateOwner(long tenantId, long storeId, OnboardingRequest req) {
        List<Map<String, Object>> roles = jdbc.queryForList("SELECT id,role_key,role_name,terminal,is_builtin FROM id_role WHERE tenant_id=1 AND store_id=11 AND deleted_at IS NULL ORDER BY id");
        long ownerRoleId = 0;
        for (Map<String, Object> r : roles) {
            long oldRoleId = ((Number) r.get("id")).longValue();
            long newRoleId = insert("INSERT INTO id_role(tenant_id,store_id,role_key,role_name,terminal,is_builtin,status) VALUES(?,?,?,?,?,?,1)",
                    tenantId, storeId, r.get("role_key"), r.get("role_name"), r.get("terminal"), r.get("is_builtin"));
            jdbc.update("INSERT INTO id_role_permission(tenant_id,store_id,role_id,permission_key) " +
                    "SELECT ?,?,?,permission_key FROM id_role_permission WHERE role_id=?", tenantId, storeId, newRoleId, oldRoleId);
            if ("OWNER".equals(r.get("role_key"))) ownerRoleId = newRoleId;
        }
        if (ownerRoleId == 0) throw new BusinessException(ErrorCode.SYSTEM_ERROR, "缺少 OWNER 角色模板");
        long ownerId = insert("INSERT INTO id_user(tenant_id,username,password_hash,nickname,phone,status) VALUES(?,?,?,?,?,1)",
                tenantId, req.ownerUsername(), passwordEncoder.encode(req.ownerPassword()),
                req.ownerName() == null ? req.ownerUsername() : req.ownerName(), req.ownerPhone());
        insert("INSERT INTO id_membership(tenant_id,store_id,user_id,role_id,display_name,status) VALUES(?,?,?,?,?,1)",
                tenantId, storeId, ownerId, ownerRoleId, req.ownerName() == null ? "老板" : req.ownerName());
        return new OwnerCreation(ownerId, ownerRoleId);
    }

    public List<Map<String, Object>> onboardings() {
        return jdbc.queryForList("SELECT id,tenant_id AS tenantId,store_id AS storeId,step,status,operator_id AS operatorId,payload_json AS payload,created_at AS createdAt FROM pf_onboarding WHERE deleted_at IS NULL ORDER BY id DESC");
    }

    public Map<String, Object> audit(int page, int pageSize) {
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,operator_id AS operatorId,action,target_type AS targetType,target_id AS targetId,payload_json AS payload,ip,result,created_at AS createdAt FROM pf_audit WHERE deleted_at IS NULL ORDER BY id DESC LIMIT ? OFFSET ?", size, (p - 1) * size);
        return Map.of("rows", rows, "total", count("SELECT COUNT(1) FROM pf_audit WHERE deleted_at IS NULL"), "page", p, "pageSize", size);
    }

    private Map<String, Object> existingOnboarding(String idemKey) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT tenant_id AS tenantId,store_id AS storeId,payload_json AS payload FROM pf_onboarding WHERE idempotency_key=? AND deleted_at IS NULL LIMIT 1", idemKey);
        if (rows.isEmpty()) return null;
        Map<String, Object> row = new HashMap<>(rows.get(0));
        try {
            JsonNode payload = objectMapper.readTree(String.valueOf(row.get("payload")));
            row.put("tenantCode", payload.path("tenantCode").asText());
            row.put("storeName", payload.path("storeName").asText());
            row.put("ownerUsername", payload.path("ownerUsername").asText());
            row.put("ownerUserId", payload.path("ownerUserId").asLong(0L));
        } catch (Exception ignored) { }
        return row;
    }

    private OnboardingResult toResult(Map<String, Object> row) {
        return new OnboardingResult(((Number) row.get("tenantId")).longValue(), ((Number) row.get("storeId")).longValue(),
                ((Number) row.getOrDefault("ownerUserId", 0L)).longValue(), String.valueOf(row.getOrDefault("tenantCode", "")),
                String.valueOf(row.getOrDefault("storeName", "")), String.valueOf(row.getOrDefault("ownerUsername", "")));
    }

    private Plan requirePlan(Long id) {
        if (id == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐不能为空");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,name,store_limit,staff_limit,price_cent,status FROM pf_plan WHERE id=? AND deleted_at IS NULL", id);
        if (rows.isEmpty() || ((Number) rows.get(0).get("status")).intValue() != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐不可用");
        Map<String, Object> r = rows.get(0);
        return new Plan(((Number) r.get("id")).longValue(), String.valueOf(r.get("name")),
                ((Number) r.get("store_limit")).intValue(), ((Number) r.get("price_cent")).longValue());
    }

    private void validateTenant(String code, String name) {
        if (code == null || !code.matches("[a-z0-9-]{3,40}")) throw new BusinessException(ErrorCode.BAD_REQUEST, "租户码需为 3–40 位小写字母/数字/中划线");
        if (count("SELECT COUNT(1) FROM tn_tenant WHERE code=? AND deleted_at IS NULL", code) > 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "租户码已存在");
        if (count("SELECT COUNT(1) FROM tn_tenant WHERE name=? AND deleted_at IS NULL", name) > 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "租户名称已存在");
    }

    private long count(String sql, Object... args) { return Objects.requireNonNull(jdbc.queryForObject(sql, Long.class, args)); }

    private long insert(String sql, Object... args) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps;
        }, kh);
        return Objects.requireNonNull(kh.getKey()).longValue();
    }

    private String json(JsonNode node) {
        try { return objectMapper.writeValueAsString(node == null ? objectMapper.createObjectNode() : node); }
        catch (Exception e) { return "{}"; }
    }

    private record Plan(long id, String name, int storeLimit, long priceCent) {}
    private record OwnerCreation(long userId, long ownerRoleId) {}
}
