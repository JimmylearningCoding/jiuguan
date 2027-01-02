package com.somtop.modules.order.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.asset.application.AssetService;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.item.domain.ItemEntity;
import com.somtop.modules.identity.domain.MembershipView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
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
import com.somtop.modules.player.application.CustomerAppService;
import com.somtop.modules.player.infrastructure.PlayerMapper;
import com.somtop.modules.qr.application.QrCodeService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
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
    private final QrCodeService qrCodeService;
    private final CustomerAppService customerAppService;
    private final MembershipMapper membershipMapper;

    public OrderService(OrderMapper orderMapper, OrderItemMapper itemMapper, PaymentMapper paymentMapper,
                        RefundMapper refundMapper, PlayerMapper playerMapper, ItemMapper catalogItemMapper,
                        SkuMapper skuMapper, ComponentMapper componentMapper, AssetService assetService, AuditService auditService,
                        ObjectMapper objectMapper, QrCodeService qrCodeService, CustomerAppService customerAppService,
                        MembershipMapper membershipMapper) {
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
        this.qrCodeService = qrCodeService;
        this.customerAppService = customerAppService;
        this.membershipMapper = membershipMapper;
    }

    private boolean isTableDealer() {
        if (!"dealer".equals(TenantContext.audience())) return false;
        List<MembershipView> roles = membershipMapper.listByUser(TenantContext.tenantId(), TenantContext.userId());
        boolean manager = roles.stream().anyMatch(r -> Objects.equals(r.storeId, TenantContext.storeId()) && Set.of("MANAGER", "OWNER").contains(r.roleKey));
        return !manager;
    }

    public void requireDealerOrderScope(Long orderId) {
        if (isTableDealer() && orderMapper.countDealerOrderAccess(TenantContext.tenantId(), TenantContext.storeId(),
                TenantContext.userId(), orderId) == 0) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只能操作本人负责牌桌的酒水订单");
        }
    }

    public Map<String, Object> dealerContext() {
        if (!isTableDealer()) return Map.of("pendingCount", 0);
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId(), dealer = TenantContext.userId();
        Map<String, Object> table = orderMapper.currentDealerTable(tenant, store, dealer);
        long pending = orderMapper.countForAssignedDealer(tenant, store, dealer, 1, null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pendingCount", pending);
        result.put("currentTable", table);
        return result;
    }

    public PageResponse page(Integer status, String keyword, int page, int pageSize) {
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        boolean dealer = isTableDealer();
        List<OrderVO> rows = (dealer
                ? orderMapper.pageForAssignedDealer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId(), status, kw, (p - 1) * size, size)
                : orderMapper.page(TenantContext.tenantId(), TenantContext.storeId(), status, kw, (p - 1) * size, size))
                .stream().map(this::toVO).toList();
        long total = dealer
                ? orderMapper.countForAssignedDealer(TenantContext.tenantId(), TenantContext.storeId(), TenantContext.userId(), status, kw)
                : orderMapper.count(TenantContext.tenantId(), TenantContext.storeId(), status, kw);
        return new PageResponse(rows, total, p, size);
    }

    public PageResponse pageForCustomer(Long customerId, int page, int pageSize) {
        PlayerEntity player = playerMapper.findByCustomer(TenantContext.tenantId(), TenantContext.storeId(), customerId);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "资产尚未开通，请联系门店");
        int p = Math.max(1, page); int size = Math.min(100, Math.max(1, pageSize));
        List<OrderVO> rows = orderMapper.pageByPlayer(TenantContext.tenantId(), TenantContext.storeId(), player.id, (p - 1) * size, size)
                .stream().map(this::toVO).toList();
        return new PageResponse(rows, orderMapper.countByPlayer(TenantContext.tenantId(), TenantContext.storeId(), player.id), p, size);
    }

    /** Poll cursor for newly created customer drink orders; null afterId returns a baseline cursor only. */
    public OrderNotificationFeed notificationFeed(Long afterId) {
        Long tenant = TenantContext.tenantId(), store = TenantContext.storeId();
        if (afterId == null) {
            return new OrderNotificationFeed(true, orderMapper.latestOrderId(tenant, store), List.of());
        }
        long cursor = Math.max(0L, afterId);
        List<OrderView> views = isTableDealer()
                ? orderMapper.newDrinkOrdersForAssignedDealer(tenant, store, TenantContext.userId(), cursor, 50)
                : orderMapper.newDrinkOrders(tenant, store, cursor, 50);
        long nextCursor = views.stream().mapToLong(v -> v.id == null ? 0L : v.id).max().orElse(cursor);
        List<OrderNotificationVO> rows = views.stream().map(this::toNotification).toList();
        return new OrderNotificationFeed(false, nextCursor, rows);
    }

    private OrderNotificationVO toNotification(OrderView v) {
        List<OrderNotificationItemVO> items = itemMapper.listByOrder(TenantContext.tenantId(), TenantContext.storeId(), v.id)
                .stream().map(line -> new OrderNotificationItemVO(notificationItemName(line), line.quantity)).toList();
        return new OrderNotificationVO(v.id, v.sid, v.playerName, v.productSummary, items,
                v.deliveryPosition, v.remark, v.createdAt == null ? null : v.createdAt.toString(),
                v.drinkCardUnits == null ? 0L : v.drinkCardUnits);
    }

    private String notificationItemName(OrderItemEntity line) {
        if (line.snapshotJson == null || line.snapshotJson.isBlank()) return "商品 #" + line.itemId;
        try {
            String name = objectMapper.readTree(line.snapshotJson).path("name").asText("");
            return name == null || name.isBlank() ? "商品 #" + line.itemId : name;
        } catch (Exception e) {
            return "商品 #" + line.itemId;
        }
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
        return create(player, req, idemKey, false, false, null);
    }

    @Transactional
    public OrderDetailVO createForCustomer(Long customerId, CreateOrderRequest req, String idemKey) {
        requireIdem(idemKey);
        if (idemKey.length() > 40) throw new BusinessException(ErrorCode.BAD_REQUEST, "顾客订单幂等键不能超过 40 个字符");
        // 同一顾客的下单串行化：并发重试等待首笔事务提交后读取原单，避免唯一键竞争变成 500。
        PlayerEntity player = playerMapper.lockByCustomer(TenantContext.tenantId(), TenantContext.storeId(), customerId);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "资产尚未开通，请联系门店");
        return create(player, req, "drink:" + customerId + ":" + idemKey, false, true, null);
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
            if (gameItem == null || !"GAME_CARD".equals(gameItem.itemType) || drinkItem == null || !"DRINK_CARD".equals(drinkItem.itemType)) continue;
            result.add(Map.of("id", item.id, "name", item.name, "priceCent", skus.get(0).cashPriceCent,
                    "gameCardItemId", game.compItemId, "gameCardQty", game.quantity,
                    "drinkCardItemId", drink.compItemId, "drinkCardQty", drink.quantity));
        }
        return result;
    }

    /** 顾客在 H5 创建待在线支付的套餐订单；此时不收款、不发卡。 */
    @Transactional
    public OrderDetailVO createOnlinePackageOrder(Long customerId, Long packageId, String idemKey) {
        requireIdem(idemKey);
        if (idemKey.length() > 40) throw new BusinessException(ErrorCode.BAD_REQUEST, "在线支付幂等键不能超过 40 个字符");
        PlayerEntity player = playerMapper.lockByCustomer(TenantContext.tenantId(), TenantContext.storeId(), customerId);
        if (player == null) throw new BusinessException(ErrorCode.NOT_FOUND, "资产尚未开通，请联系门店");
        ItemEntity pkgItem = catalogItemMapper.findOne(packageId, TenantContext.tenantId(), TenantContext.storeId());
        if (pkgItem == null || !"PACKAGE".equals(pkgItem.itemType) || pkgItem.sellStatus == null || pkgItem.sellStatus != 1)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用或不存在");
        availablePackages().stream().filter(p -> Objects.equals(p.get("id"), packageId)).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用或配置不完整"));
        SkuEntity sku = skuMapper.listByItem(TenantContext.tenantId(), TenantContext.storeId(), packageId).get(0);
        return create(player, new CreateOrderRequest(player.sid, List.of(new ItemInput(packageId, sku.id, 1)),
                "PACKAGE_ONLINE", null, "在线支付套餐"), "online:" + customerId + ":" + idemKey, true, false, "PACKAGE_ONLINE");
    }

    /** 在线支付到账后发放套餐权益并完成订单；重复调用是幂等的。 */
    @Transactional
    public void fulfillOnlinePackageOrder(Long orderId, Long onlinePaymentId) {
        OrderEntity order = lock(orderId);
        if (order == null) throw new BusinessException(ErrorCode.NOT_FOUND, "订单不存在");
        if (!"PACKAGE_ONLINE".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "不是在线支付套餐订单");
        if (order.status == 2) return;
        if (order.status != 0) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "在线支付订单状态异常");
        long paid = paymentMapper.paid(order.tenantId, order.storeId, order.id);
        if (paid < order.totalCent) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "在线支付订单未收款");
        List<OrderItemEntity> lines = itemMapper.listByOrder(order.tenantId, order.storeId, order.id);
        if (lines.size() != 1) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "在线支付套餐订单明细异常");
        OrderItemEntity line = lines.get(0);
        List<ComponentSnapshot> components = snapshotComponents(line);
        if (components.isEmpty()) {
            List<ComponentEntity> current = componentMapper.listByPackage(order.tenantId, order.storeId, line.itemId);
            components = current.stream().map(c -> new ComponentSnapshot(c.compItemId, c.compType, c.quantity, c.expireDays)).toList();
        }
        ComponentSnapshot game = components.stream().filter(c -> "GAME_CARD".equals(c.compType)).findFirst().orElse(null);
        ComponentSnapshot drink = components.stream().filter(c -> "DRINK_CARD".equals(c.compType)).findFirst().orElse(null);
        if (game == null || drink == null || game.quantity() == null || game.quantity() <= 0 || drink.quantity() == null || drink.quantity() <= 0)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐权益快照不完整");
        String prefix = "online:" + onlinePaymentId;
        assetService.grantItemForBiz(order.tenantId, order.storeId, order.playerId, game.compItemId(), game.quantity(),
                "PACKAGE", "ORDER-" + order.id, prefix + ":game", "在线支付套餐游戏卡入账", null);
        assetService.grantItemForBiz(order.tenantId, order.storeId, order.playerId, drink.compItemId(), drink.quantity() * 1000L,
                "PACKAGE", "ORDER-" + order.id, prefix + ":drink", "在线支付套餐酒卡入账", null);
        order.status = 2; order.completedAt = LocalDateTime.now(); order.handlerId = null;
        orderMapper.updateById(order);
        auditService.record("ORDER_ONLINE_FULFILL", "ORDER", order.id, 1, Map.of("onlinePaymentId", onlinePaymentId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderDetailVO confirmPackage(ConfirmPackageRequest req, String idemKey) {
        requireIdem(idemKey);
        if (idemKey.length() > 64 || !Boolean.TRUE.equals(req.posReceived())
                || !Set.of("POS_CARD", "POS_QR").contains(req.posMethod())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请先确认 POS 已收款及收款方式");
        }
        PlayerEntity player = requirePlayer(req.playerSid());
        String key = "pkg:" + idemKey;
        // Serialize confirmations for this package before reading the committed order for this key.
        ItemEntity lockedPackage = catalogItemMapper.lockOne(req.packageId(), TenantContext.tenantId(), TenantContext.storeId());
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
        if (lockedPackage == null || !"PACKAGE".equals(lockedPackage.itemType) || lockedPackage.sellStatus == null || lockedPackage.sellStatus != 1)
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用或不存在");
        Map<String, Object> pkg = availablePackages().stream().filter(p -> p.get("id").equals(req.packageId())).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐未启用或配置不完整"));
        SkuEntity sku = skuMapper.listByItem(TenantContext.tenantId(), TenantContext.storeId(), req.packageId()).get(0);
        OrderDetailVO created = create(player, new CreateOrderRequest(player.sid,
                List.of(new ItemInput(req.packageId(), sku.id, 1)), "PACKAGE_POS", null, "POS 已收款后荷官确认套餐"), key, true, false, "PACKAGE_POS");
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

    private OrderDetailVO create(PlayerEntity player, CreateOrderRequest req, String idemKey,
                                 boolean packageConfirmed, boolean drinkOrder, String packageType) {
        requireIdem(idemKey);
        if (req.items() == null || req.items().isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "订单不能为空");
        if (req.items().size() > 20) throw new BusinessException(ErrorCode.BAD_REQUEST, "单笔订单最多 20 行商品");
        OrderEntity previous = orderMapper.findByIdem(idemKey);
        if (previous != null) return repeatCreate(previous, player, req, packageConfirmed, drinkOrder, packageType);
        long total = 0, drinkUnits = 0;
        Long drinkCardItemId = null;
        List<ItemSnapshot> snapshots = new ArrayList<>();
        for (ItemInput in : req.items()) {
            if (in.quantity() == null || in.quantity() <= 0 || in.quantity() > 99) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "每行商品数量须为 1–99");
            }
            ItemEntity item = catalogItemMapper.findOne(in.itemId(), TenantContext.tenantId(), TenantContext.storeId());
            if (item == null || item.sellStatus == null || item.sellStatus != 1) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "商品已下架或不存在");
            }
            if ("PACKAGE".equals(item.itemType) && !packageConfirmed) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "套餐须由荷官确认 POS 已收款");
            }
            if (drinkOrder && !"PRODUCT".equals(item.itemType)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "顾客酒卡订单仅允许普通饮品，套餐须走 POS 确认");
            }
            if (!drinkOrder && !packageConfirmed && "PRODUCT".equals(item.itemType)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "饮品只能由顾客使用酒卡下单，不能创建现金订单");
            }
            SkuEntity sku = null;
            if (in.skuId() != null) {
                sku = skuMapper.findOne(in.skuId(), TenantContext.tenantId(), TenantContext.storeId(), item.id);
                if (sku == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "规格不属于该商品或已停用");
            }
            long price = 0, cardUnits = 0;
            if (drinkOrder) {
                if (sku == null || sku.unitsPrice == null || sku.unitsPrice <= 0
                        || sku.drinkCardItemId == null) {
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR, "饮品规格尚未配置有效的酒卡价格");
                }
                ItemEntity card = catalogItemMapper.findOne(sku.drinkCardItemId, TenantContext.tenantId(), TenantContext.storeId());
                if (card == null || !"DRINK_CARD".equals(card.itemType) || card.sellStatus == null || card.sellStatus != 1) {
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR, "饮品结算酒卡不存在或已停用");
                }
                if (drinkCardItemId != null && !drinkCardItemId.equals(sku.drinkCardItemId)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "不同酒卡请分单结算");
                }
                drinkCardItemId = sku.drinkCardItemId;
                try {
                    cardUnits = Math.multiplyExact(sku.unitsPrice, in.quantity().longValue());
                    drinkUnits = Math.addExact(drinkUnits, cardUnits);
                } catch (ArithmeticException e) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "酒卡核销数量超出允许范围");
                }
            } else {
                price = sku != null && sku.cashPriceCent != null ? sku.cashPriceCent : 0L;
                total += price * in.quantity();
            }
            snapshots.add(new ItemSnapshot(item.id, sku == null ? null : sku.id, item.name, item.itemType, item.unit,
                    in.quantity(), price, sku == null ? null : sku.skuCode,
                    drinkOrder ? sku.drinkCardItemId : null, drinkOrder ? sku.unitsPrice : 0,
                    "PACKAGE".equals(item.itemType) ? componentSnapshots(item) : List.of()));
        }
        OrderEntity order = new OrderEntity();
        order.tenantId = TenantContext.tenantId(); order.storeId = TenantContext.storeId();
        order.playerId = player.id; order.status = drinkOrder ? 1 : 0; order.totalCent = total;
        order.drinkCardItemId = drinkCardItemId; order.drinkCardUnits = drinkUnits;
        Map<String, Object> seat = drinkOrder ? customerAppService.currentSeat() : Map.of();
        order.deliveryType = drinkOrder ? "DRINK_CARD" : (packageConfirmed && packageType != null ? packageType : req.deliveryType());
        order.deliveryPosition = drinkOrder ? drinkDeliveryPosition(req, seat) : req.deliveryPosition();
        if (seat != null && !seat.isEmpty()) {
            order.deliveryBattleId = ((Number) seat.get("battleId")).longValue();
            order.deliveryTableId = ((Number) seat.get("tableId")).longValue();
        }
        order.remark = req.remark();
        order.operatorId = TenantContext.userId(); order.handlerId = "customer".equals(TenantContext.audience()) ? null : TenantContext.userId(); order.idempotencyKey = idemKey;
        try { orderMapper.insert(order); }
        catch (DuplicateKeyException e) {
            OrderEntity concurrent = orderMapper.findByIdem(idemKey);
            if (concurrent == null) throw e;
            return repeatCreate(concurrent, player, req, packageConfirmed, drinkOrder, packageType);
        }
        for (ItemSnapshot s : snapshots) {
            OrderItemEntity oi = new OrderItemEntity();
            oi.tenantId = order.tenantId; oi.storeId = order.storeId; oi.orderId = order.id;
            oi.itemId = s.itemId(); oi.skuId = s.skuId(); oi.quantity = s.quantity();
            oi.unitPriceCent = s.priceCent(); oi.refundQty = 0; oi.snapshotJson = json(s);
            itemMapper.insert(oi);
        }
        if (drinkOrder) {
            assetService.consumeItemForBiz(order.tenantId, order.storeId, order.playerId, drinkCardItemId, drinkUnits,
                    "DRINK_ORDER", "ORDER-" + order.id, idemKey + ":card", "饮品酒卡核销");
        }
        auditService.record("ORDER_CREATE", "ORDER", order.id, 1, Map.of("playerId", player.id, "totalCent", total,
                "deliveryType", order.deliveryType == null ? "" : order.deliveryType, "drinkCardUnits", drinkUnits));
        return detail(order.id);
    }

    String drinkDeliveryPosition(CreateOrderRequest req) {
        return drinkDeliveryPosition(req, customerAppService.currentSeat());
    }

    private String drinkDeliveryPosition(CreateOrderRequest req, Map<String, Object> seat) {
        if (seat != null && !seat.isEmpty()) return seat.get("tableName") + " " + seat.get("seatNo") + "号座";
        String type = req.deliveryType();
        if (type == null || !type.startsWith("BOOTH:")) return req.deliveryPosition();
        try {
            Long boothId = Long.valueOf(type.substring(6));
            Map<String, Object> booth = qrCodeService.booth(boothId);
            return booth.get("name") + "（" + booth.get("boothNo") + "号）";
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "无效的吧台二维码");
        }
    }

    private OrderDetailVO repeatCreate(OrderEntity previous, PlayerEntity player, CreateOrderRequest req,
                                       boolean packageConfirmed, boolean drinkOrder, String packageType) {
        String expectedType = drinkOrder ? "DRINK_CARD" : packageConfirmed ? packageType : previous.deliveryType;
        if (!previous.tenantId.equals(TenantContext.tenantId()) || !previous.storeId.equals(TenantContext.storeId())
                || !previous.playerId.equals(player.id) || !Objects.equals(expectedType, previous.deliveryType)
                || (drinkOrder && !"DRINK_CARD".equals(previous.deliveryType))
                || (!drinkOrder && !packageConfirmed
                    && ("DRINK_CARD".equals(previous.deliveryType) || "PACKAGE_POS".equals(previous.deliveryType) || "PACKAGE_ONLINE".equals(previous.deliveryType)))
                || (!drinkOrder && packageConfirmed && !Objects.equals(expectedType, previous.deliveryType))) {
            throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已用于其他顾客或订单类型");
        }
        OrderDetailVO old = detail(previous.id);
        if (old.items().size() != req.items().size()) {
            throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已用于其他商品明细");
        }
        for (int i = 0; i < req.items().size(); i++) {
            ItemInput input = req.items().get(i);
            OrderItemVO oldItem = old.items().get(i);
            if (!Objects.equals(input.itemId(), oldItem.itemId()) || !Objects.equals(input.skuId(), oldItem.skuId())
                    || !Objects.equals(input.quantity(), oldItem.quantity())) {
                throw new BusinessException(ErrorCode.IDEMPOTENT_CONFLICT, "幂等键已用于其他商品明细");
            }
        }
        return old;
    }

    @Transactional
    public OrderDetailVO pay(Long id, PayRequest req, String idemKey) {
        requireIdem(idemKey);
        OrderEntity order = lock(id);
        // 迁移前的 PICKUP 饮品单仍可能待付款，不能通过旧订单入口绕过酒卡结算。
        boolean hasProduct = itemMapper.listByOrder(order.tenantId, order.storeId, order.id).stream()
                .anyMatch(line -> isProductLine(line, order));
        if ("DRINK_CARD".equals(order.deliveryType) || hasProduct) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "饮品仅支持酒卡核销，禁止现金/POS/钱包/欠费等收款");
        }
        if ("PACKAGE_ONLINE".equals(order.deliveryType)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "在线支付订单由支付成功通知自动入账，不能手工收款");
        }
        if (paymentMapper.findByIdem(idemKey) != null) return detail(id);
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

    private boolean isProductLine(OrderItemEntity line, OrderEntity order) {
        if (line.snapshotJson != null) {
            try {
                if ("PRODUCT".equals(objectMapper.readTree(line.snapshotJson).path("itemType").asText())) return true;
            } catch (JsonProcessingException e) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "历史订单商品快照异常，请联系管理员核对后处理");
            }
        }
        ItemEntity item = catalogItemMapper.findOne(line.itemId, order.tenantId, order.storeId);
        return item != null && "PRODUCT".equals(item.itemType);
    }

    @Transactional
    public OrderDetailVO deliver(Long id) {
        OrderEntity order = lock(id);
        if (order.status == 2) return detail(id);
        if (order.status == 3 || order.status == 4) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "订单已关闭/退款");
        if ("PACKAGE_ONLINE".equals(order.deliveryType)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "在线支付订单由系统自动发放权益，不能手工确认送达");
        }
        boolean drink = "DRINK_CARD".equals(order.deliveryType);
        if (drink && (order.status != 1 || order.drinkCardUnits == null || order.drinkCardUnits <= 0)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "酒卡核销状态不完整，不能交付");
        }
        if (!drink) {
            long paid = paymentMapper.paid(order.tenantId, order.storeId, order.id);
            if (paid < order.totalCent) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "订单未收款");
        }
        order.status = 2; order.completedAt = LocalDateTime.now();
        if (!"customer".equals(TenantContext.audience())) order.handlerId = TenantContext.userId();
        orderMapper.updateById(order);
        auditService.record("ORDER_DELIVER", "ORDER", id, 1, Map.of("drinkCardUnits", drink ? order.drinkCardUnits : 0));
        return detail(id);
    }

    @Transactional
    public OrderDetailVO cancel(Long id, String reason, String idemKey) {
        requireIdem(idemKey);
        OrderEntity order = lock(id);
        if ("PACKAGE_POS".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "套餐退款及返卡规则待确认，请联系管理员处理");
        if ("PACKAGE_ONLINE".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "在线套餐退款及返卡规则待确认，请联系管理员处理");
        if ("DRINK_CARD".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "饮品取消、返卡及有效期规则待商家确认，当前不允许自动取消或返卡");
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
        if ("PACKAGE_ONLINE".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "在线套餐退款及返卡规则待确认，请联系管理员处理");
        if ("DRINK_CARD".equals(order.deliveryType)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "饮品取消、返卡及有效期规则待商家确认，禁止现金退款或自动返卡");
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
        return new OrderVO(v.id, v.playerId, v.sid, v.playerName, v.status, v.totalCent,
                v.drinkCardItemId, v.drinkCardUnits == null ? 0 : v.drinkCardUnits, v.paidCent, v.refundedCent,
                v.deliveryType, v.deliveryPosition, v.remark, v.productSummary, v.itemCount,
                v.createdAt == null ? null : v.createdAt.toString(), v.completedAt == null ? null : v.completedAt.toString(),
                v.handlerId, v.handlerName, v.handlerUsername);
    }

    private List<ComponentSnapshot> componentSnapshots(ItemEntity item) {
        return componentMapper.listByPackage(item.tenantId, item.storeId, item.id).stream()
                .map(c -> new ComponentSnapshot(c.compItemId, c.compType, c.quantity, c.expireDays)).toList();
    }

    private List<ComponentSnapshot> snapshotComponents(OrderItemEntity line) {
        if (line.snapshotJson == null || line.snapshotJson.isBlank()) return List.of();
        try {
            JsonNode components = objectMapper.readTree(line.snapshotJson).path("components");
            if (!components.isArray()) return List.of();
            List<ComponentSnapshot> result = new ArrayList<>();
            for (JsonNode c : components) {
                result.add(new ComponentSnapshot(c.path("compItemId").isNumber() ? c.path("compItemId").asLong() : null,
                        c.path("compType").asText(null), c.path("quantity").isNumber() ? c.path("quantity").asInt() : null,
                        c.path("expireDays").isNumber() ? c.path("expireDays").asInt() : null));
            }
            return result;
        } catch (Exception e) { return List.of(); }
    }

    private record ComponentSnapshot(Long compItemId, String compType, Integer quantity, Integer expireDays) {}

    private record ItemSnapshot(Long itemId, Long skuId, String name, String itemType, String unit,
                                Integer quantity, Long priceCent, String skuCode,
                                Long drinkCardItemId, Long drinkCardUnits, List<ComponentSnapshot> components) {}
}
