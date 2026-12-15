package com.nitnk.FeFlagAndReConfig.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class BillingCheckoutRequest {
    @NotBlank(message = "Plan is required")
    private String plan; // "hobby" | "pro" | "enterprise"

    @NotBlank(message = "Billing cycle is required")
    private String billingCycle; // "monthly" | "yearly"

    private String paymentType; // "card" | "upi"
    private String cardholderName;
    private String cardBrand;
    private String cardLast4;
    private String cardExpiry;
    private String upiId;
    private String billingEmail;
    private String billingCompany;
    private String billingAddress;
    private String billingCity;
    private String billingState;
    private String billingPostalCode;
    private String billingCountry;
    private String taxId;
}
