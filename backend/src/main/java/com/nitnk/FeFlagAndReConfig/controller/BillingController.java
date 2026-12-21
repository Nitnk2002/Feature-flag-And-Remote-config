package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.dto.request.BillingCheckoutRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.PaymentMethodUpdateRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.BillingSummaryResponse;
import com.nitnk.FeFlagAndReConfig.services.AuthorizationService;
import com.nitnk.FeFlagAndReConfig.services.BillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{projectId}/billing")
@Tag(name = "Billing", description = "Subscription plans, checkout payment processing, payment methods, and invoice history")
@SecurityRequirement(name = "bearerAuth")
public class BillingController {

    private final BillingService billingService;
    private final AuthorizationService authorizationService;

    public BillingController(BillingService billingService, AuthorizationService authorizationService) {
        this.billingService = billingService;
        this.authorizationService = authorizationService;
    }

    @Operation(summary = "Get current billing summary & invoices")
    @GetMapping
    public ResponseEntity<BillingSummaryResponse> getBilling(@PathVariable String projectId) {
        authorizationService.verifyProjectAccess(projectId);
        return ResponseEntity.ok(billingService.getBillingSummary(projectId));
    }

    @Operation(summary = "Process plan checkout and generate an invoice (ADMIN/OWNER only)")
    @PostMapping("/checkout")
    public ResponseEntity<BillingSummaryResponse> checkout(
            @PathVariable String projectId,
            @Valid @RequestBody BillingCheckoutRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireAdminOrOwner();
        return ResponseEntity.ok(billingService.processCheckout(projectId, request));
    }

    @Operation(summary = "Update saved payment method (ADMIN/OWNER only)")
    @PutMapping("/payment-method")
    public ResponseEntity<BillingSummaryResponse> updatePaymentMethod(
            @PathVariable String projectId,
            @Valid @RequestBody PaymentMethodUpdateRequest request) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireAdminOrOwner();
        return ResponseEntity.ok(billingService.updatePaymentMethod(projectId, request));
    }

    @Operation(summary = "Cancel paid subscription and downgrade to Hobby (Free) (ADMIN/OWNER only)")
    @PostMapping("/cancel")
    public ResponseEntity<BillingSummaryResponse> cancelSubscription(@PathVariable String projectId) {
        authorizationService.verifyProjectAccess(projectId);
        authorizationService.requireAdminOrOwner();
        return ResponseEntity.ok(billingService.cancelSubscription(projectId));
    }
}
