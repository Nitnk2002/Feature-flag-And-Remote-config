package com.nitnk.FeFlagAndReConfig.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "billing_invoices")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class BillingInvoiceEntity {
    @Id
    private String id;

    @Indexed
    private String orgId;

    @Indexed(unique = true)
    private String invoiceNumber;

    private String plan;
    private String billingCycle;
    private long amountCents;
    private String currency;
    private String status; // "PAID", "FREE", "REFUNDED"
    private String paymentMethodSummary;
    private String billingEmail;
    private String billingName;
    private String billingCompany;
    private String billingAddress;
    private String billingCity;
    private String billingState;
    private String billingPostalCode;
    private String billingCountry;
    private String taxId;
    private long subtotalCents;
    private long discountCents;
    private long taxCents;
    private LocalDateTime periodStart;
    private LocalDateTime periodEnd;

    @CreatedDate
    private LocalDateTime createdAt;
}
