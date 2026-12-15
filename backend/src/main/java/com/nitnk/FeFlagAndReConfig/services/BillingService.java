package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.dto.request.BillingCheckoutRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.PaymentMethodUpdateRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.BillingSummaryResponse;
import com.nitnk.FeFlagAndReConfig.entity.BillingInvoiceEntity;
import com.nitnk.FeFlagAndReConfig.entity.FeatureFlagEntity;
import com.nitnk.FeFlagAndReConfig.entity.OrganizationEntity;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.BillingInvoiceRepository;
import com.nitnk.FeFlagAndReConfig.repository.FeatureFlagRepository;
import com.nitnk.FeFlagAndReConfig.repository.OrganizationRepository;
import com.nitnk.FeFlagAndReConfig.repository.ProjectRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class BillingService {

    private final ProjectRepository projectRepository;
    private final OrganizationRepository organizationRepository;
    private final BillingInvoiceRepository invoiceRepository;
    private final FeatureFlagRepository featureFlagRepository;

    public BillingService(
            ProjectRepository projectRepository,
            OrganizationRepository organizationRepository,
            BillingInvoiceRepository invoiceRepository,
            FeatureFlagRepository featureFlagRepository) {
        this.projectRepository = projectRepository;
        this.organizationRepository = organizationRepository;
        this.invoiceRepository = invoiceRepository;
        this.featureFlagRepository = featureFlagRepository;
    }

    public BillingSummaryResponse getBillingSummary(String projectId) {
        OrganizationEntity org = resolveOrganization(projectId);
        return buildSummary(org, projectId, null);
    }

    public BillingSummaryResponse processCheckout(String projectId, BillingCheckoutRequest request) {
        OrganizationEntity org = resolveOrganization(projectId);

        String plan = normalizePlan(request.getPlan());
        String cycle = normalizeCycle(request.getBillingCycle());
        long amountCents = calculateAmountCents(plan, cycle);

        String paymentSummary = "No payment required";
        if (amountCents > 0) {
            String paymentType = request.getPaymentType() != null
                    ? request.getPaymentType().trim().toLowerCase(Locale.ROOT)
                    : "card";

            if ("upi".equals(paymentType)) {
                String upiId = request.getUpiId() != null ? request.getUpiId().trim() : "";
                if (upiId.isBlank() || !upiId.contains("@")) {
                    throw new IllegalArgumentException("Please enter a valid UPI ID (e.g. name@upi)");
                }
                String maskedUpi = maskUpiId(upiId);
                org.setPaymentMethodType("upi");
                org.setPaymentMethodBrand("UPI");
                org.setPaymentMethodLast4(maskedUpi);
                org.setPaymentMethodExpiry(null);
                paymentSummary = "UPI (" + maskedUpi + ")";
            } else {
                String last4 = sanitizeLast4(request.getCardLast4());
                String expiry = request.getCardExpiry() != null ? request.getCardExpiry().trim() : "";
                String brand = (request.getCardBrand() != null && !request.getCardBrand().isBlank())
                        ? request.getCardBrand().trim()
                        : "Card";
                if (expiry.isBlank() || !expiry.matches("^(0[1-9]|1[0-2])/[0-9]{2}$")) {
                    throw new IllegalArgumentException("Please enter a valid card expiry in MM/YY format");
                }
                org.setPaymentMethodType("card");
                org.setPaymentMethodBrand(brand);
                org.setPaymentMethodLast4(last4);
                org.setPaymentMethodExpiry(expiry);
                paymentSummary = brand + " •••• " + last4;
            }
        }

        if (request.getCardholderName() != null && !request.getCardholderName().isBlank()) {
            org.setBillingName(request.getCardholderName().trim());
        }
        if (request.getBillingCompany() != null) {
            org.setBillingCompany(request.getBillingCompany().trim());
        }
        if (request.getBillingEmail() != null && !request.getBillingEmail().isBlank()) {
            org.setBillingEmail(request.getBillingEmail().trim().toLowerCase(Locale.ROOT));
        }
        if (request.getBillingAddress() != null) {
            org.setBillingAddress(request.getBillingAddress().trim());
        }
        if (request.getBillingCity() != null) {
            org.setBillingCity(request.getBillingCity().trim());
        }
        if (request.getBillingState() != null) {
            org.setBillingState(request.getBillingState().trim());
        }
        if (request.getBillingPostalCode() != null) {
            org.setBillingPostalCode(request.getBillingPostalCode().trim());
        }
        if (request.getBillingCountry() != null) {
            org.setBillingCountry(request.getBillingCountry().trim());
        }
        if (request.getTaxId() != null) {
            org.setTaxId(request.getTaxId().trim());
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime periodEnd = amountCents > 0
                ? ("yearly".equals(cycle) ? now.plusYears(1) : now.plusMonths(1))
                : null;
        long baseCents = calculateBaseCents(plan, cycle);
        long discountCents = Math.max(0L, baseCents - amountCents);

        org.setPlan(plan);
        org.setBillingCycle(cycle);
        org.setSubscriptionStatus(amountCents > 0 ? "active" : "free");
        org.setNextBillingDate(periodEnd);
        org.setUpdatedAt(now);
        organizationRepository.save(org);

        BillingInvoiceEntity invoice = new BillingInvoiceEntity();
        invoice.setOrgId(org.getId());
        invoice.setInvoiceNumber("INV-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT));
        invoice.setPlan(plan);
        invoice.setBillingCycle(cycle);
        invoice.setSubtotalCents(baseCents);
        invoice.setDiscountCents(discountCents);
        invoice.setTaxCents(0L);
        invoice.setAmountCents(amountCents);
        invoice.setCurrency("USD");
        invoice.setStatus(amountCents > 0 ? "PAID" : "FREE");
        invoice.setPaymentMethodSummary(paymentSummary);
        invoice.setBillingEmail(org.getBillingEmail());
        invoice.setBillingName(org.getBillingName());
        invoice.setBillingCompany(org.getBillingCompany());
        invoice.setBillingAddress(org.getBillingAddress());
        invoice.setBillingCity(org.getBillingCity());
        invoice.setBillingState(org.getBillingState());
        invoice.setBillingPostalCode(org.getBillingPostalCode());
        invoice.setBillingCountry(org.getBillingCountry());
        invoice.setTaxId(org.getTaxId());
        invoice.setPeriodStart(now);
        invoice.setPeriodEnd(periodEnd);
        invoice.setCreatedAt(now);
        BillingInvoiceEntity savedInvoice = invoiceRepository.save(invoice);

        return buildSummary(org, projectId, savedInvoice);
    }

    public BillingSummaryResponse updatePaymentMethod(String projectId, PaymentMethodUpdateRequest request) {
        OrganizationEntity org = resolveOrganization(projectId);
        String paymentType = request.getPaymentType().trim().toLowerCase(Locale.ROOT);

        if ("upi".equals(paymentType)) {
            String upiId = request.getUpiId() != null ? request.getUpiId().trim() : "";
            if (upiId.isBlank() || !upiId.contains("@")) {
                throw new IllegalArgumentException("Please enter a valid UPI ID (e.g. name@upi)");
            }
            org.setPaymentMethodType("upi");
            org.setPaymentMethodBrand("UPI");
            org.setPaymentMethodLast4(maskUpiId(upiId));
            org.setPaymentMethodExpiry(null);
        } else {
            String last4 = sanitizeLast4(request.getCardLast4());
            String expiry = request.getCardExpiry() != null ? request.getCardExpiry().trim() : "";
            if (expiry.isBlank() || !expiry.matches("^(0[1-9]|1[0-2])/[0-9]{2}$")) {
                throw new IllegalArgumentException("Please enter a valid card expiry in MM/YY format");
            }
            org.setPaymentMethodType("card");
            org.setPaymentMethodBrand(
                    request.getCardBrand() != null && !request.getCardBrand().isBlank()
                            ? request.getCardBrand().trim()
                            : "Visa");
            org.setPaymentMethodLast4(last4);
            org.setPaymentMethodExpiry(expiry);
        }

        if (request.getCardholderName() != null && !request.getCardholderName().isBlank()) {
            org.setBillingName(request.getCardholderName().trim());
        }
        if (request.getBillingEmail() != null && !request.getBillingEmail().isBlank()) {
            org.setBillingEmail(request.getBillingEmail().trim().toLowerCase(Locale.ROOT));
        }
        org.setUpdatedAt(LocalDateTime.now());
        organizationRepository.save(org);

        return buildSummary(org, projectId, null);
    }

    public BillingSummaryResponse cancelSubscription(String projectId) {
        OrganizationEntity org = resolveOrganization(projectId);
        org.setPlan("hobby");
        org.setBillingCycle("monthly");
        org.setSubscriptionStatus("free");
        org.setNextBillingDate(null);
        org.setUpdatedAt(LocalDateTime.now());
        organizationRepository.save(org);
        return buildSummary(org, projectId, null);
    }

    private OrganizationEntity resolveOrganization(String projectId) {
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
        return organizationRepository.findById(project.getOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found for project: " + projectId));
    }

    private BillingSummaryResponse buildSummary(
            OrganizationEntity org,
            String projectId,
            BillingInvoiceEntity latestInvoice) {
        String plan = normalizePlan(org.getPlan() != null ? org.getPlan() : "hobby");
        String cycle = normalizeCycle(org.getBillingCycle() != null ? org.getBillingCycle() : "monthly");
        long priceCents = calculateAmountCents(plan, cycle);

        long totalEvaluations = 0L;
        List<FeatureFlagEntity> flags = featureFlagRepository.findByProjectId(projectId);
        if (flags != null) {
            for (FeatureFlagEntity flag : flags) {
                totalEvaluations += flag.getEvaluations();
            }
        }

        List<BillingInvoiceEntity> invoices = invoiceRepository.findByOrgIdOrderByCreatedAtDesc(org.getId());

        BillingSummaryResponse.PaymentMethodSummary paymentMethod = null;
        if (org.getPaymentMethodLast4() != null && !org.getPaymentMethodLast4().isBlank()) {
            paymentMethod = BillingSummaryResponse.PaymentMethodSummary.builder()
                    .type(org.getPaymentMethodType() != null ? org.getPaymentMethodType() : "card")
                    .brand(org.getPaymentMethodBrand() != null ? org.getPaymentMethodBrand() : "Card")
                    .last4(org.getPaymentMethodLast4())
                    .expiry(org.getPaymentMethodExpiry())
                    .billingName(org.getBillingName())
                    .billingCompany(org.getBillingCompany())
                    .billingEmail(org.getBillingEmail())
                    .billingAddress(org.getBillingAddress())
                    .billingCity(org.getBillingCity())
                    .billingState(org.getBillingState())
                    .billingPostalCode(org.getBillingPostalCode())
                    .billingCountry(org.getBillingCountry())
                    .taxId(org.getTaxId())
                    .build();
        }

        return BillingSummaryResponse.builder()
                .orgId(org.getId())
                .orgName(org.getName())
                .plan(plan)
                .planDisplayName(getPlanDisplayName(plan))
                .billingCycle(cycle)
                .subscriptionStatus(org.getSubscriptionStatus() != null
                        ? org.getSubscriptionStatus()
                        : ("hobby".equals(plan) ? "free" : "active"))
                .priceCents(priceCents)
                .nextBillingDate(org.getNextBillingDate())
                .monthlyRequestLimit(getPlanRequestLimit(plan))
                .currentMonthlyRequests(totalEvaluations)
                .paymentMethod(paymentMethod)
                .invoices(invoices)
                .latestInvoice(latestInvoice)
                .build();
    }

    private String normalizePlan(String plan) {
        if (plan == null) {
            return "hobby";
        }
        String normalized = plan.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "hobby", "developer", "free" -> "hobby";
            case "pro" -> "pro";
            case "enterprise" -> "enterprise";
            default -> throw new IllegalArgumentException("Unsupported plan: " + plan);
        };
    }

    private String normalizeCycle(String cycle) {
        if (cycle == null) {
            return "monthly";
        }
        String normalized = cycle.trim().toLowerCase(Locale.ROOT);
        if (!"monthly".equals(normalized) && !"yearly".equals(normalized)) {
            throw new IllegalArgumentException("Billing cycle must be 'monthly' or 'yearly'");
        }
        return normalized;
    }

    private long calculateBaseCents(String plan, String cycle) {
        long monthlyCents = switch (plan) {
            case "pro" -> 4900L;
            case "enterprise" -> 19900L;
            default -> 0L;
        };
        return "yearly".equals(cycle) ? monthlyCents * 12L : monthlyCents;
    }

    private long calculateAmountCents(String plan, String cycle) {
        long monthlyCents = switch (plan) {
            case "pro" -> 4900L;         // $49.00 / mo
            case "enterprise" -> 19900L; // $199.00 / mo
            default -> 0L;               // $0.00 / mo
        };
        if ("yearly".equals(cycle)) {
            // 20% annual discount (12 months * 0.8)
            return Math.round(monthlyCents * 12 * 0.8);
        }
        return monthlyCents;
    }

    private String getPlanDisplayName(String plan) {
        return switch (plan) {
            case "pro" -> "Pro";
            case "enterprise" -> "Enterprise";
            default -> "Hobby (Free)";
        };
    }

    private long getPlanRequestLimit(String plan) {
        return switch (plan) {
            case "pro" -> 1_000_000L;
            case "enterprise" -> 10_000_000L;
            default -> 10_000L;
        };
    }

    private String sanitizeLast4(String last4) {
        if (last4 == null) {
            throw new IllegalArgumentException("Card last 4 digits are required");
        }
        String digits = last4.replaceAll("[^0-9]", "");
        if (digits.length() < 4) {
            throw new IllegalArgumentException("Please enter a valid card number");
        }
        return digits.substring(digits.length() - 4);
    }

    private String maskUpiId(String upiId) {
        int at = upiId.indexOf('@');
        if (at <= 2) {
            return "***" + upiId.substring(at);
        }
        return upiId.substring(0, 2) + "***" + upiId.substring(at);
    }
}
