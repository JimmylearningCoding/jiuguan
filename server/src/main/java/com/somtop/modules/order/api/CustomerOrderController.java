package com.somtop.modules.order.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.context.TenantContext;
import com.somtop.modules.order.api.dto.OrderDtos.*;
import com.somtop.modules.order.application.OrderService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/customer/orders")
public class CustomerOrderController {
    private final OrderService orderService;
    public CustomerOrderController(OrderService orderService) { this.orderService = orderService; }

    @GetMapping
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<PageResponse> list(@RequestParam(defaultValue = "1") int page,
                                        @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(orderService.pageForCustomer(TenantContext.userId(), page, pageSize));
    }

    @PostMapping
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<OrderDetailVO> create(@Valid @RequestBody CreateOrderRequest request,
                                           @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(orderService.createForCustomer(TenantContext.userId(), request, idemKey));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<OrderDetailVO> detail(@PathVariable Long id) {
        return ApiResult.ok(orderService.customerDetail(TenantContext.userId(), id));
    }
}
