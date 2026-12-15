package com.nitnk.FeFlagAndReConfig.dto.response;

import com.nitnk.FeFlagAndReConfig.entity.BillingInvoiceEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class BillingSummaryResponse {
    private String orgId;
    private String orgName;
    private String plan;
    private String planDisplayName;
    private String billingCycle;
    private String subscriptionStatus;
    private long priceCents;
    private LocalDateTime nextBillingDate;
    private long monthlyRequestLimit;
    private long currentMonthlyRequests;
    private PaymentMethodSummary paymentMethod;
    private List<BillingInvoiceEntity> invoices;
    private BillingInvoiceEntity latestInvoice;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class PaymentMethodSummary {
        private String type; // "card" | "upi"
        private String brand;
        private String last4;
        private String expiry;
        private String billingName;
        private String billingCompany;
        private String billingEmail;
        private String billingAddress;
        private String billingCity;
        private String billingState;
        private String billingPostalCode;
        private String billingCountry;
        private String taxId;
    }
}
