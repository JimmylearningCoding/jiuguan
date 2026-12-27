package com.somtop.modules.platform.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.security.JwtUser;
import com.somtop.modules.identity.api.dto.AuthDtos.ImpersonateRequest;
import com.somtop.modules.identity.api.dto.AuthDtos.ImpersonateResponse;
import com.somtop.modules.platform.api.dto.PlatformDtos.*;
import com.somtop.modules.platform.application.PlatformAdminService;
import com.somtop.modules.platform.application.PlatformService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/platform/v1")
public class PlatformController {
    private final PlatformService service;
    private final PlatformAdminService admin;

    public PlatformController(PlatformService service, PlatformAdminService admin) {
        this.service = service;
        this.admin = admin;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("@perm.has('platform:dashboard:view')")
    public ApiResult<Map<String, Object>> dashboard() { return ApiResult.ok(admin.dashboard()); }

    @GetMapping("/tenants")
    @PreAuthorize("@perm.has('platform:tenant:view')")
    public ApiResult<List<Map<String, Object>>> tenants() { return ApiResult.ok(admin.tenants()); }

    @PostMapping("/tenants")
    @PreAuthorize("@perm.has('platform:tenant:create')")
    public ApiResult<Map<String, Object>> createTenant(@Valid @RequestBody TenantRequest request) {
        return ApiResult.ok(admin.createTenant(request));
    }

    @PatchMapping("/tenants/{id}/status")
    @PreAuthorize("@perm.has('platform:tenant:update')")
    public ApiResult<Void> tenantStatus(@PathVariable Long id, @RequestBody TenantStatusRequest request) {
        admin.updateTenantStatus(id, request.status());
        return ApiResult.ok(null);
    }

    @PatchMapping("/tenants/{id}/branding")
    @PreAuthorize("@perm.has('platform:tenant:update')")
    public ApiResult<Void> tenantBranding(@PathVariable Long id, @Valid @RequestBody TenantBrandingRequest request) {
        admin.updateTenantBranding(id, request.brandName());
        return ApiResult.ok(null);
    }

    @GetMapping("/stores")
    @PreAuthorize("@perm.has('platform:store:view')")
    public ApiResult<List<Map<String, Object>>> stores(@RequestParam(required = false) Long tenantId) {
        return ApiResult.ok(admin.stores(tenantId));
    }

    @PatchMapping("/stores/{id}/status")
    @PreAuthorize("@perm.has('platform:store:update')")
    public ApiResult<Void> storeStatus(@PathVariable Long id, @RequestBody StoreStatusRequest request) {
        admin.updateStoreStatus(id, request.status());
        return ApiResult.ok(null);
    }

    @PostMapping("/stores/{id}/impersonate")
    @PreAuthorize("@perm.has('platform:store:impersonate')")
    public ApiResult<ImpersonateResponse> impersonate(@PathVariable Long id,
                                                      @Valid @RequestBody ImpersonateRequest request,
                                                      @AuthenticationPrincipal JwtUser principal) {
        return ApiResult.ok(service.impersonate(id, request.reason(), Long.parseLong(principal.userId())));
    }

    @GetMapping("/plans")
    @PreAuthorize("@perm.has('platform:plan:view')")
    public ApiResult<List<Map<String, Object>>> plans() { return ApiResult.ok(admin.plans()); }

    @PostMapping("/plans")
    @PreAuthorize("@perm.has('platform:plan:update')")
    public ApiResult<Map<String, Object>> createPlan(@Valid @RequestBody PlanRequest request) {
        return ApiResult.ok(admin.createPlan(request));
    }

    @PatchMapping("/plans/{id}")
    @PreAuthorize("@perm.has('platform:plan:update')")
    public ApiResult<Void> updatePlan(@PathVariable Long id, @Valid @RequestBody PlanRequest request) {
        admin.updatePlan(id, request);
        return ApiResult.ok(null);
    }

    @GetMapping("/subscriptions")
    @PreAuthorize("@perm.has('platform:plan:view')")
    public ApiResult<List<Map<String, Object>>> subscriptions() { return ApiResult.ok(admin.subscriptions()); }

    @PostMapping("/subscriptions")
    @PreAuthorize("@perm.has('platform:plan:update')")
    public ApiResult<Map<String, Object>> createSubscription(@Valid @RequestBody SubscriptionRequest request) {
        return ApiResult.ok(admin.createSubscription(request));
    }

    @GetMapping("/bills")
    @PreAuthorize("@perm.has('platform:billing:view')")
    public ApiResult<List<Map<String, Object>>> bills() { return ApiResult.ok(admin.bills()); }

    @PostMapping("/bills")
    @PreAuthorize("@perm.has('platform:billing:update')")
    public ApiResult<Map<String, Object>> createBill(@Valid @RequestBody BillingRequest request) {
        return ApiResult.ok(admin.createBill(request));
    }

    @PostMapping("/bills/{id}/pay")
    @PreAuthorize("@perm.has('platform:billing:update')")
    public ApiResult<Void> payBill(@PathVariable Long id, @Valid @RequestBody BillingPayRequest request) {
        admin.payBill(id, request.method());
        return ApiResult.ok(null);
    }

    @GetMapping("/features")
    @PreAuthorize("@perm.has('platform:feature:view')")
    public ApiResult<List<Map<String, Object>>> features(@RequestParam(required = false) Long tenantId,
                                                         @RequestParam(required = false) Long storeId) {
        return ApiResult.ok(admin.features(tenantId, storeId));
    }

    @PostMapping("/features")
    @PreAuthorize("@perm.has('platform:feature:update')")
    public ApiResult<Void> grant(@Valid @RequestBody FeatureRequest request) {
        admin.grantFeature(request);
        return ApiResult.ok(null);
    }

    @GetMapping("/templates")
    @PreAuthorize("@perm.has('platform:template:view')")
    public ApiResult<List<Map<String, Object>>> templates() { return ApiResult.ok(admin.templates()); }

    @PostMapping("/templates")
    @PreAuthorize("@perm.has('platform:template:update')")
    public ApiResult<Map<String, Object>> createTemplate(@Valid @RequestBody TemplateRequest request) {
        return ApiResult.ok(admin.createTemplate(request));
    }

    @PatchMapping("/templates/{id}")
    @PreAuthorize("@perm.has('platform:template:update')")
    public ApiResult<Void> updateTemplate(@PathVariable Long id, @Valid @RequestBody TemplateRequest request) {
        admin.updateTemplate(id, request);
        return ApiResult.ok(null);
    }

    @PostMapping("/onboarding/validate")
    @PreAuthorize("@perm.has('platform:onboarding:update')")
    public ApiResult<Map<String, Object>> validateOnboarding(@Valid @RequestBody OnboardingRequest request) {
        return ApiResult.ok(admin.validateOnboarding(request));
    }

    @PostMapping("/onboarding/commit")
    @PreAuthorize("@perm.has('platform:onboarding:update')")
    public ApiResult<OnboardingResult> commitOnboarding(@Valid @RequestBody OnboardingRequest request,
                                                        @RequestHeader(value = "Idempotency-Key", required = false) String idemKey) {
        return ApiResult.ok(admin.commitOnboarding(request, idemKey));
    }

    @GetMapping("/onboarding")
    @PreAuthorize("@perm.has('platform:onboarding:view')")
    public ApiResult<List<Map<String, Object>>> onboarding() { return ApiResult.ok(admin.onboardings()); }

    @GetMapping("/audit")
    @PreAuthorize("@perm.has('platform:audit:view')")
    public ApiResult<Map<String, Object>> audit(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.ok(admin.audit(page, pageSize));
    }
}
