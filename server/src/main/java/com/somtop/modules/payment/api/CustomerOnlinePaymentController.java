package com.somtop.modules.payment.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.context.TenantContext;
import com.somtop.modules.payment.api.dto.OnlinePaymentDtos.*;
import com.somtop.modules.payment.application.OnlinePaymentService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/customer/online-payments")
public class CustomerOnlinePaymentController {
    private final OnlinePaymentService service;
    public CustomerOnlinePaymentController(OnlinePaymentService service) { this.service = service; }

    @GetMapping("/availability")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<OnlinePaymentAvailability> availability() {
        return ApiResult.ok(service.availability());
    }

    @PostMapping("/packages")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<OnlinePaymentSession> createPackage(@Valid @RequestBody CreatePackagePaymentRequest request,
                                                          @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(service.createPackagePayment(TenantContext.userId(), request.packageId(), idemKey));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<OnlinePaymentSession> status(@PathVariable Long id) {
        return ApiResult.ok(service.getStatus(TenantContext.userId(), id));
    }

    @PostMapping("/{id}/mock-pay")
    @PreAuthorize("@perm.has('customer:self')")
    public ApiResult<OnlinePaymentSession> mockPay(@PathVariable Long id) {
        return ApiResult.ok(service.mockPay(TenantContext.userId(), id));
    }
}
