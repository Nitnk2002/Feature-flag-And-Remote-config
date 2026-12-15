package com.nitnk.FeFlagAndReConfig.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "organizations")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class OrganizationEntity {
    @Id
    private String id;
    private String name;

    @Indexed(unique = true)
    private String slug;

    private String plan; // "hobby", "pro", "enterprise"
    private int memberCount;

    // Billing & subscription metadata (non-sensitive display fields only; never store raw PAN/CVV)
    private String billingCycle; // "monthly" | "yearly"
    private String subscriptionStatus; // "active" | "free" | "canceled"
    private LocalDateTime nextBillingDate;
    private String paymentMethodType; // "card" | "upi"
    private String paymentMethodBrand; // "Visa", "Mastercard", "Amex", "UPI"
    private String paymentMethodLast4;
    private String paymentMethodExpiry;
    private String billingName;
    private String billingCompany;
    private String billingEmail;
    private String billingAddress;
    private String billingCity;
    private String billingState;
    private String billingPostalCode;
    private String billingCountry;
    private String taxId;

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}
