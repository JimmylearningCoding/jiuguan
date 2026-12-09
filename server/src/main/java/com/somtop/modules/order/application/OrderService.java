package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.item.domain.ComponentEntity;
import com.somtop.modules.item.domain.SkuEntity;
import com.somtop.modules.item.infrastructure.ComponentMapper;
import com.somtop.modules.item.infrastructure.ItemMapper;
import com.somtop.modules.item.infrastructure.SkuMapper;
import com.somtop.modules.order.api.dto.OrderDtos.*;
import com.somtop.modules.order.domain.OrderEntity;
import com.somtop.modules.order.domain.OrderItemEntity;
import com.somtop.modules.order.domain.OrderView;
import com.somtop.modules.order.infrastructure.OrderItemMapper;
import com.somtop.modules.order.infrastructure.OrderMapper;
import com.somtop.modules.payment.domain.PaymentEntity;
import com.somtop.modules.payment.domain.RefundEntity;
import com.somtop.modules.payment.infrastructure.PaymentMapper;
import com.somtop.modules.payment.infrastructure.RefundMapper;
import com.somtop.modules.player.domain.PlayerEntity;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class OrderService {
    private static final Set<String> METHODS = Set.of("POS_CARD", "POS_QR", "CASH", "TRANSFER", "BALANCE", "TICKET", "DEBT", "COMP");
    private final OrderMapper orderMapper;
    private final OrderItemMapper itemMapper;
    private final PaymentMapper paymentMapper;
    private final RefundMapper refundMapper;
    private final PlayerMapper playerMapper;
    private final ItemMapper catalogItemMapper;
    private final SkuMapper skuMapper;
    private final ComponentMapper componentMapper;
    private final AssetService assetService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public OrderService(OrderMapper orderMapper, OrderItemMapper itemMapper, PaymentMapper paymentMapper,
                        RefundMapper refundMapper, PlayerMapper playerMapper, ItemMapper catalogItemMapper,
                        SkuMapper skuMapper, ComponentMapper componentMapper, AssetService assetService, AuditService auditService, ObjectMapper objectMapper) {
        this.orderMapper = orderMapper;
        this.itemMapper = itemMapper;
        this.paymentMapper = paymentMapper;
        this.refundMapper = refundMapper;
        this.playerMapper = playerMapper;
        this.catalogItemMapper = catalogItemMapper;
        this.skuMapper = skuMapper;
        this.componentMapper = componentMapper;
        this.assetService = assetService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public PageResponse page(Integer status, String keyword, int page, int pageSize) {
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        List<OrderVO> rows = orderMapper.page(TenantContext.tenantId(), TenantContext.storeId(), status, kw, (p - 1) * size, size)
                .stream().map(this::toVO).toList();
        return new PageResponse(rows, orderMapper.count(TenantContext.tenantId(), TenantContext.storeId(), status, kw), p, size);
    }

    public PageResponse pageForCustomer(Long customerId, int page, int pageSize) {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), customerId);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "资产尚未开通，请联系门店");
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        List<OrderVO> rows = orderMapper.pageByPlayer(TenantContext.tenantId(), TenantContext.storeId(), player.id, (p - 1) * size, size)
                .stream().map(this::toVO).toList();
        return new PageResponse(rows, orderMapper.countByPlayer(TenantContext.tenantId(), TenantContext.storeId(), player.id), p, size);
    }

    public OrderDetailVO detail(Long id) {
        OrderView order = orderMapper.view(id, TenantContext.tenantId(), TenantContext.storeId());
        if (order == null) throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        return detail(order);
    }

    public OrderDetailVO customerDetail(Long customerId, Long orderId) {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), customerId);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "资产尚未开通，请联系门店");
        OrderView order = orderMapper.view(orderId, TenantContext.tenantId(), TenantContext.storeId());
        if (order == null || !order.playerId.equals(player.id)) throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        return detail(order);
    }

    @Transactional
    public OrderDetailVO createForStaff(CreateOrderRequest req, String idemKey) {
        PlayerEntity player = requirePlayer(req.playerSid());
        return create(player, req, idemKey, false);
    }

    @Transactional
    public OrderDetailVO createForCustomer(Long customerId, CreateOrderRequest req, String idemKey) {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), customerId);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "资产尚未开通，请联系门店");
        return create(player, req, idemKey, false);
    }

    public List<Map<String, Object>> availablePackages() {
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId();
        List<Map<String, Object>> result = new ArrayList<>();
        for (ItemEntity item : catalogItemMapper.listSelling(tenant, store)) {
            if (!"PACKAGE".equals(item.itemType)) continue;
            List<ComponentEntity> components = componentMapper.listByPackage(tenant, store, item.id);
            ComponentEntity game = components.stream().filter(c -> "GAME_CARD".equals(c.compType)).findFirst().orElse(null);
            ComponentEntity drink = components.stream().filter(c -> "DRINK_CARD".equals(c.compType)).findFirst().orElse(null);
            List<SkuEntity> skus = skuMapper.listByItem(tenant, store, item.id);
            if (game == null || drink == null || game.quantity == null || game.quantity <= 0 || drink.quantity == null
                    || drink.quantity <= 0 || skus.size() != 1 || skus.get(0).cashPriceCent == null || skus.get(0).cashPriceCent <= 0) continue;
            ItemEntity gameItem = catalogItemMapper.findOne(game.compItemId, tenant, store);
            ItemEntity drinkItem = catalogItemMapper.findOne(drink.compItemId, tenant, store);
            if (gameItem == null || !"TICKET".equals(gameItem.itemType) || drinkItem == null || !"DRINK_CARD".equals(drinkItem.itemType)) continue;
            result.add(Map.of("id", item.id, "name", item.name, "priceCent", skus.get(0).cashPriceCent,
                    "gameCardItemId", game.compItemId, "gameCardQty", game.quantity,
                    "drinkCardItemId", drink.compItemId, "drinkCardQty", drink.quantity));
        }
        return result;
    }

    @Transactional
    public OrderDetailVO confirmPackage(ConfirmPackageRequest req, String idemKey) {
        requireIdem(idemKey);
        if (idemKey.length() > 64 || !Boolean.TRUE.equals(req.posReceived())
                || !Set.of("POS_CARD", "POS_QR").contains(req.posMethod())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请先确认 POS 已收款及收款方式");
        }
        PlayerEntity player = requirePlayer(req.playerSid());
        String key = "pkg:" + idemKey;
        OrderEntity previous = orderMapper.findByIdem(key);
        if (previous != null) {
            OrderDetailVO old = detail(previous.id);
            if (!previous.tenantId.equals(TenantContext.tenantId()) || !previous.storeId.equals(TenantContext.storeId())
                    || !previous.playerId.equals(player.id) || old.items().size() != 1
                    || !old.items().get(0).itemId().equals(req.packageId())
                    || !"PACKAGE_POS".equals(previous.deliveryType)
                    || old.payments().stream().noneMatch(p -> req.posMethod().equals(p.method))) {
                throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已用于其他套餐或顾客");
            }
            return old;
        }
        ItemEntity lockedPackage = catalogItemMapper.lockOne(req.packageId(), TenantContext.tenantId(), TenantContext.storeId());
        if (lockedPackage == null || !"PACKAGE".equals(lockedPackage.itemType) || lockedPackage.sellStatus == null || lockedPackage.sellStatus != 1)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用或不存在");
        Map<String, Object> pkg = availablePackages().stream().filter(p -> p.get("id").equals(req.packageId())).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用或配置不完整"));
        SkuEntity sku = skuMapper.listByItem(TenantContext.tenantId(), TenantContext.storeId(), req.packageId()).get(0);
        OrderDetailVO created = create(player, new CreateOrderRequest(player.sid,
                List.of(new ItemInput(req.packageId(), sku.id, 1)), "PACKAGE_POS", null, "POS 已收款后荷官确认套餐"), key, true);
        if (!created.order().playerId().equals(player.id) || created.items().size() != 1
                || !created.items().get(0).itemId().equals(req.packageId())) {
            throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已用于其他套餐或顾客");
        }
        Long orderId = created.order().id();
        pay(orderId, new PayRequest(req.posMethod(), null, null, "荷官确认 POS 已收款"), key + ":pay");
        assetService.grantItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                (Long) pkg.get("gameCardItemId"), ((Number) pkg.get("gameCardQty")).longValue(),
                "PACKAGE", "ORDER-" + orderId, key + ":game", "套餐游戏卡入账", null);
        assetService.grantItemForBiz(TenantContext.tenantId(), TenantContext.storeId(), player.id,
                (Long) pkg.get("drinkCardItemId"), ((Number) pkg.get("drinkCardQty")).longValue() * 1000L,
                "PACKAGE", "ORDER-" + orderId, key + ":drink", "套餐酒卡入账", null);
        return deliver(orderId);
    }

    private OrderDetailVO create(PlayerEntity player, CreateOrderRequest req, String idemKey, boolean packageConfirmed) {
        requireIdem(idemKey);
        if (orderMapper.findByIdem(idemKey) != null) return detail(orderMapper.findByIdem(idemKey).id);
        if (req.items() == null || req.items().isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "订单不能为空");
        long total = 0;
        List<ItemSnapshot> snapshots = new ArrayList<>();
        for (ItemInput in : req.items()) {
            if (in.quantity() == null || in.quantity() <= 0) throw new BusinessException(ErrorCode.BAD_REQUEST, "商品数量必须大于 0");
            ItemEntity item = catalogItemMapper.findOne(in.itemId(), TenantContext.tenantId(), TenantContext.storeId());
            if (item == null || item.sellStatus == null || item.sellStatus != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "商品已下架");
            if ("PACKAGE".equals(item.itemType) && !packageConfirmed) throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐须由荷官确认 POS 已收款");
            SkuEntity sku = null;
            if (in.skuId() != null) {
                sku = skuMapper.findOne(in.skuId(), TenantContext.tenantId(), TenantContext.storeId(), item.id);
                if (sku == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "规格不属于该商品");
            }
            long price = sku != null && sku.cashPriceCent != null ? sku.cashPriceCent : 0L;
            total += price * in.quantity();
            snapshots.add(new ItemSnapshot(item.id, sku == null ? null : sku.id, item.name, item.itemType, item.unit,
                    in.quantity(), price, sku == null ? null : sku.skuCode));
        }
        OrderEntity order = new OrderEntity();
        order.tenantId = TenantContext.tenantId(); order.storeId = TenantContext.storeId();
        order.playerId = player.id; order.status = 0; order.totalCent = total;
        order.deliveryType = req.deliveryType(); order.deliveryPosition = req.deliveryPosition();
        order.remark = req.remark(); order.operatorId = TenantContext.userId(); order.idempotencyKey = idemKey;
        try { orderMapper.insert(order); }
        catch (DuplicateKeyException e) { return detail(orderMapper.findByIdem(idemKey).id); }
        for (ItemSnapshot s : snapshots) {
            OrderItemEntity oi = new OrderItemEntity();
            oi.tenantId = order.tenantId; oi.storeId = order.storeId; oi.orderId = order.id;
            oi.itemId = s.itemId(); oi.skuId = s.skuId(); oi.quantity = s.quantity();
            oi.unitPriceCent = s.priceCent(); oi.refundQty = 0; oi.snapshotJson = json(s);
            itemMapper.insert(oi);
        }
        auditService.record("ORDER_CREATE", "ORDER", order.id, 1, Map.of("playerId", player.id, "totalCent", total));
        return detail(order.id);
    }

    @Transactional
    public OrderDetailVO pay(Long id, PayRequest req, String idemKey) {
        requireIdem(idemKey);
        if (paymentMapper.findByIdem(idemKey) != null) return detail(id);
        OrderEntity order = lock(id);
        if (order.status == 3 || order.status == 4) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "订单已关闭/退款");
        long paid = paymentMapper.paid(order.tenantId, order.storeId, order.id);
        if (paid >= order.totalCent) return detail(id);
        String method = req.method().toUpperCase();
        if (!METHODS.contains(method)) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法收款方式");
        long amount = order.totalCent - paid;
        if ("BALANCE".equals(method)) {
            assetService.debitWalletForBiz(order.tenantId, order.storeId, order.playerId, amount, "ORDER", "ORDER-" + order.id,
                    idemKey + ":wallet", "订单收款");
        } else if ("TICKET".equals(method)) {
            if (req.ticketItemId() == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "TICKET 收款需指定票券");
            assetService.consumeItemForBiz(order.tenantId, order.storeId, order.playerId, req.ticketItemId(),
                    req.ticketQty() == null ? 1 : req.ticketQty(), "ORDER", "ORDER-" + order.id,
                    idemKey + ":ticket", "订单收款");
        } else if ("DEBT".equals(method)) {
            assetService.createDebtForBiz(order.tenantId, order.storeId, order.playerId, amount, "PACKAGE", "ORDER-" + order.id, "订单欠费");
        }
        PaymentEntity payment = new PaymentEntity();
        payment.tenantId = order.tenantId; payment.storeId = order.storeId; payment.playerId = order.playerId;
        payment.bizType = "ORDER"; payment.bizId = String.valueOf(order.id); payment.method = method;
        payment.amountCent = amount; payment.status = 1; payment.operatorId = TenantContext.userId();
        payment.paidAt = LocalDateTime.now(); payment.remark = req.remark(); payment.idempotencyKey = idemKey;
        try { paymentMapper.insert(payment); }
        catch (DuplicateKeyException ignored) { return detail(id); }
        auditService.record("ORDER_PAY", "ORDER", order.id, 2, Map.of("method", method, "amountCent", amount));
        return detail(id);
    }

    @Transactional
    public OrderDetailVO deliver(Long id) {
        OrderEntity order = lock(id);
        if (order.status == 3 || order.status == 4) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "订单已关闭/退款");
        long paid = paymentMapper.paid(order.tenantId, order.storeId, order.id);
        if (paid < order.totalCent) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "订单未收款");
        order.status = 2; order.completedAt = LocalDateTime.now();
        orderMapper.updateById(order);
        auditService.record("ORDER_DELIVER", "ORDER", id, 1, Map.of());
        return detail(id);
    }

    @Transactional
    public OrderDetailVO cancel(Long id, String reason, String idemKey) {
        requireIdem(idemKey);
        OrderEntity order = lock(id);
        if ("PACKAGE_POS".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐退款及返卡规则待确认，请联系管理员处理");
        if (order.status == 3 || order.status == 4) return detail(id);
        long paid = paymentMapper.paid(order.tenantId, order.storeId, order.id);
        if (paid > 0) {
            refundInternal(order, paid, reason == null ? "取消订单退款" : reason, null, null, idemKey + ":cancel");
            order.status = 4;
        } else {
            order.status = 3;
        }
        orderMapper.updateById(order);
        auditService.record("ORDER_CANCEL", "ORDER", id, 2, Map.of("reason", reason == null ? "" : reason));
        return detail(id);
    }

    @Transactional
    public OrderDetailVO refund(Long id, RefundRequest req, String idemKey) {
        requireIdem(idemKey);
        if (refundMapper.findByIdem(idemKey) != null) return detail(id);
        OrderEntity order = lock(id);
        if ("PACKAGE_POS".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐退款及返卡规则待确认，请联系管理员处理");
        long paid = paymentMapper.paid(order.tenantId, order.storeId, order.id);
        long refunded = refundMapper.refunded(order.tenantId, order.storeId, order.id);
        long amount = req.amountCent() == null ? paid - refunded : req.amountCent();
        if (amount <= 0 || amount > paid - refunded) throw new BusinessException(ErrorCode.BAD_REQUEST, "退款金额不合法");
        refundInternal(order, amount, req.reason(), req.method(), req.ticketItemId(), idemKey);
        order.status = (refunded + amount) >= paid ? 4 : 2;
        orderMapper.updateById(order);
        auditService.record("ORDER_REFUND", "ORDER", id, 2, Map.of("amountCent", amount, "reason", req.reason()));
        return detail(id);
    }

    private void refundInternal(OrderEntity order, long amount, String reason, String method, Long ticketItemId, String idemKey) {
        PaymentEntity payment = paymentMapper.listByOrder(order.tenantId, order.storeId, order.id).stream()
                .filter(p -> p.status == 1).findFirst().orElse(null);
        if (payment == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "没有可退款的收款记录");
        String refundMethod = method == null || method.isBlank() ? payment.method : method.toUpperCase();
        RefundEntity refund = new RefundEntity();
        refund.tenantId = order.tenantId; refund.storeId = order.storeId;
        refund.paymentId = payment.id; refund.orderId = order.id; refund.amountCent = amount;
        refund.method = refundMethod; refund.reason = reason; refund.idempotencyKey = idemKey;
        refund.status = 1; refund.operatorId = TenantContext.userId(); refund.refundedAt = LocalDateTime.now();
        refundMapper.insert(refund);
        if ("BALANCE".equals(refundMethod)) {
            assetService.creditWalletForBiz(order.tenantId, order.storeId, order.playerId, amount, 0, "REFUND", "ORDER-" + order.id,
                    idemKey + ":wallet", "订单退款", null);
        } else if ("TICKET".equals(refundMethod) && ticketItemId != null) {
            assetService.grantItemForBiz(order.tenantId, order.storeId, order.playerId, ticketItemId, 1, "REFUND", "ORDER-" + order.id,
                    idemKey + ":ticket", "订单退款", null);
        }
        long refunded = refundMapper.refunded(order.tenantId, order.storeId, order.id);
        if (refunded >= payment.amountCent) {
            payment.status = 3;
            paymentMapper.updateById(payment);
        }
    }

    public LedgerResponse ledger(String method, String date, int page, int pageSize) {
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        LocalDate d = date == null || date.isBlank() ? null : LocalDate.parse(date);
        String m = method == null || method.isBlank() ? null : method;
        List<?> rows = paymentMapper.ledger(TenantContext.tenantId(), TenantContext.storeId(), m, d, (p - 1) * size, size);
        return new LedgerResponse(rows, paymentMapper.ledgerCount(TenantContext.tenantId(), TenantContext.storeId(), m, d), p, size);
    }

    public Map<String, Object> summary(String date) {
        LocalDate d = date == null || date.isBlank() ? null : LocalDate.parse(date);
        long total = paymentMapper.total(TenantContext.tenantId(), TenantContext.storeId(), d);
        long refund = paymentMapper.refundTotal(TenantContext.tenantId(), TenantContext.storeId(), d);
        List<Map<String, Object>> methods = paymentMapper.summary(TenantContext.tenantId(), TenantContext.storeId(), d);
        return Map.of("date", d == null ? "" : d.toString(), "totalCent", total, "refundCent", refund,
                "netCent", total - refund, "methods", methods);
    }

    private OrderDetailVO detail(OrderView view) {
        Long tenantId = TenantContext.tenantId(), storeId = TenantContext.storeId();
        List<OrderItemVO> items = itemMapper.listByOrder(tenantId, storeId, view.id).stream()
                .map(i -> new OrderItemVO(i.id, i.itemId, i.skuId, i.quantity, i.unitPriceCent, i.refundQty, i.snapshotJson)).toList();
        return new OrderDetailVO(toVO(view), items,
                paymentMapper.listByOrder(tenantId, storeId, view.id), refundMapper.listByOrder(tenantId, storeId, view.id));
    }

    private OrderView view(Long id) {
        OrderView v = orderMapper.view(id, TenantContext.tenantId(), TenantContext.storeId());
        if (v == null) throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        return v;
    }

    private OrderEntity lock(Long id) {
        OrderEntity order = orderMapper.lock(id, TenantContext.tenantId(), TenantContext.storeId());
        if (order == null) throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        return order;
    }

    private PlayerEntity requirePlayer(String sid) {
        PlayerEntity player = playerMapper.findEntityBySid(TenantContext.tenantId(), TenantContext.storeId(), sid);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        return player;
    }

    private void requireIdem(String key) {
        if (key == null || key.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "缺少 Idempotency-Key");
        if (key.length() > 80) throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 过长");
    }

    private String json(ItemSnapshot s) {
        try { return objectMapper.writeValueAsString(s); } catch (Exception e) { return "{}"; }
    }

    private OrderVO toVO(OrderView v) {
        return new OrderVO(v.id, v.playerId, v.sid, v.playerName, v.status, v.totalCent, v.paidCent, v.refundedCent,
                v.deliveryType, v.deliveryPosition, v.remark, v.itemCount,
                v.createdAt == null ? null : v.createdAt.toString(), v.completedAt == null ? null : v.completedAt.toString());
    }

    private record ItemSnapshot(Long itemId, Long skuId, String name, String itemType, String unit,
                                Integer quantity, Long priceCent, String skuCode) {}
}
