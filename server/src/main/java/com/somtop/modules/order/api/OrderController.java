package com.somtop.modules.order.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.order.api.dto.OrderDtos.*;
import com.somtop.modules.order.application.BusinessRecordService;
import com.somtop.modules.order.application.OrderExportService;
import com.somtop.modules.order.application.OrderService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class OrderController {
    private final OrderService orderService;
    private final OrderExportService orderExportService;
    private final BusinessRecordService businessRecordService;
    public OrderController(OrderService orderService, OrderExportService orderExportService, BusinessRecordService businessRecordService) {
        this.orderService = orderService;
        this.orderExportService = orderExportService;
        this.businessRecordService = businessRecordService;
    }

    @GetMapping("/orders")
    @PreAuthorize("@perm.has('order:view')")
    public ApiResult<?> list(@RequestParam(required = false) Integer status,
                             @RequestParam(required = false) String keyword,
                             @RequestParam(required = false) String recordType,
                             @RequestParam(required = false) String from,
                             @RequestParam(required = false) String to,
                             @RequestParam(defaultValue = "1") int page,
                             @RequestParam(defaultValue = "20") int pageSize) {
        if (recordType != null && !recordType.isBlank())
            return ApiResult.ok(businessRecordService.page(recordType, status, keyword, from, to, page, pageSize));
        return ApiResult.ok(orderService.page(status, keyword, page, pageSize));
    }

    @GetMapping("/orders/dealer-context")
    @PreAuthorize("@perm.has('order:view')")
    public ApiResult<Map<String, Object>> dealerContext() { return ApiResult.ok(orderService.dealerContext()); }

    @PostMapping("/orders")
    @PreAuthorize("@perm.has('order:create')")
    public ApiResult<OrderDetailVO> create(@Valid @RequestBody CreateOrderRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(orderService.createForStaff(request, idemKey));
    }

    @GetMapping("/orders/packages")
    @PreAuthorize("@perm.has('order:create')")
    public ApiResult<List<Map<String, Object>>> packages() { return ApiResult.ok(orderService.availablePackages()); }

    @PostMapping("/orders/package-pos")
    @PreAuthorize("@perm.has('order:create') and @perm.has('payment:create')")
    public ApiResult<OrderDetailVO> confirmPackage(@Valid @RequestBody ConfirmPackageRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(orderService.confirmPackage(request, idemKey));
    }

    @GetMapping("/orders/notifications/new-drinks")
    @PreAuthorize("@perm.has('order:view')")
    public ApiResult<OrderNotificationFeed> newDrinkOrders(@RequestParam(required = false) Long afterId) {
        return ApiResult.ok(orderService.notificationFeed(afterId));
    }

    @GetMapping("/orders/export")
    @PreAuthorize("@perm.has('order:view')")
    public void export(@RequestParam(defaultValue = "all") String mode,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false) String keyword,
                       HttpServletResponse response) throws Exception {
        byte[] data = orderExportService.export(mode, status, keyword);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"));
        String name = URLEncoder.encode("吧台订单明细-" + stamp + ".xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + name);
        response.getOutputStream().write(data);
    }

    @GetMapping("/orders/{id}")
    @PreAuthorize("@perm.has('order:view')")
    public ApiResult<OrderDetailVO> detail(@PathVariable Long id) {
        orderService.requireDealerOrderScope(id);
        return ApiResult.ok(orderService.detail(id));
    }

    @PostMapping("/orders/{id}/pay")
    @PreAuthorize("@perm.has('payment:create')")
    public ApiResult<OrderDetailVO> pay(@PathVariable Long id, @Valid @RequestBody PayRequest request,
                                        @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(orderService.pay(id, request, idemKey));
    }

    @PostMapping("/orders/{id}/deliver")
    @PreAuthorize("@perm.has('order:deliver')")
    public ApiResult<OrderDetailVO> deliver(@PathVariable Long id) {
        orderService.requireDealerOrderScope(id);
        return ApiResult.ok(orderService.deliver(id));
    }

    @PostMapping("/orders/{id}/cancel")
    @PreAuthorize("@perm.has('order:cancel')")
    public ApiResult<OrderDetailVO> cancel(@PathVariable Long id, @RequestBody(required = false) CancelRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(orderService.cancel(id, request == null ? null : request.reason(), idemKey));
    }

    @PostMapping("/orders/{id}/refund")
    @PreAuthorize("@perm.has('payment:refund')")
    public ApiResult<OrderDetailVO> refund(@PathVariable Long id, @Valid @RequestBody RefundRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(orderService.refund(id, request, idemKey));
    }

    @GetMapping("/payments/ledger")
    @PreAuthorize("@perm.has('payment:view')")
    public ApiResult<LedgerResponse> ledger(@RequestParam(required = false) String method,
                                            @RequestParam(required = false) String date,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(orderService.ledger(method, date, page, pageSize));
    }

    @GetMapping("/payments/summary")
    @PreAuthorize("@perm.has('payment:view')")
    public ApiResult<Map<String, Object>> summary(@RequestParam(required = false) String date) {
        return ApiResult.ok(orderService.summary(date));
    }
}
