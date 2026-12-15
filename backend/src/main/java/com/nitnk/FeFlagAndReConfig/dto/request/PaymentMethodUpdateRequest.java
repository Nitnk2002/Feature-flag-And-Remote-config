package com.nitnk.FeFlagAndReConfig.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PaymentMethodUpdateRequest {
    @NotBlank(message = "Payment type is required")
    private String paymentType; // "card" | "upi"

    private String cardholderName;
    private String cardBrand;
    private String cardLast4;
    private String cardExpiry;
    private String upiId;
    private String billingEmail;
}
