package com.nitnk.FeFlagAndReConfig;

import com.nitnk.FeFlagAndReConfig.dto.request.BillingCheckoutRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.PaymentMethodUpdateRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.BillingSummaryResponse;
import com.nitnk.FeFlagAndReConfig.entity.BillingInvoiceEntity;
import com.nitnk.FeFlagAndReConfig.entity.OrganizationEntity;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.repository.BillingInvoiceRepository;
import com.nitnk.FeFlagAndReConfig.repository.FeatureFlagRepository;
import com.nitnk.FeFlagAndReConfig.repository.OrganizationRepository;
import com.nitnk.FeFlagAndReConfig.repository.ProjectRepository;
import com.nitnk.FeFlagAndReConfig.services.BillingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingTests {

    @Mock private ProjectRepository projectRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private BillingInvoiceRepository invoiceRepository;
    @Mock private FeatureFlagRepository featureFlagRepository;

    @Test
    void processCheckout_upgradesToProYearlyWithDiscountAndGeneratesInvoice() {
        BillingService service = new BillingService(
                projectRepository, organizationRepository, invoiceRepository, featureFlagRepository);

        ProjectEntity project = new ProjectEntity();
        project.setId("proj-1");
        project.setOrgId("org-1");

        OrganizationEntity org = new OrganizationEntity();
        org.setId("org-1");
        org.setName("Demo Org");
        org.setPlan("hobby");

        when(projectRepository.findById("proj-1")).thenReturn(Optional.of(project));
        when(organizationRepository.findById("org-1")).thenReturn(Optional.of(org));
        when(organizationRepository.save(any(OrganizationEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.save(any(BillingInvoiceEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.findByOrgIdOrderByCreatedAtDesc("org-1")).thenReturn(List.of());
        when(featureFlagRepository.findByProjectId("proj-1")).thenReturn(List.of());

        BillingCheckoutRequest req = new BillingCheckoutRequest();
        req.setPlan("pro");
        req.setBillingCycle("yearly");
        req.setPaymentType("card");
        req.setCardBrand("Visa");
        req.setCardLast4("4242");
        req.setCardExpiry("12/28");
        req.setCardholderName("Demo User");
        req.setBillingEmail("demo@flagflow.dev");

        BillingSummaryResponse res = service.processCheckout("proj-1", req);

        assertEquals("pro", res.getPlan());
        assertEquals("yearly", res.getBillingCycle());
        assertEquals("active", res.getSubscriptionStatus());
        assertEquals(47040L, res.getPriceCents()); // $49 * 12 * 0.8 = $470.40
        assertNotNull(res.getNextBillingDate());
        assertNotNull(res.getLatestInvoice());
        assertTrue(res.getLatestInvoice().getInvoiceNumber().startsWith("INV-"));
        assertEquals("PAID", res.getLatestInvoice().getStatus());
        assertEquals("Visa •••• 4242", res.getLatestInvoice().getPaymentMethodSummary());
    }

    @Test
    void updatePaymentMethod_masksUpiIdProperly() {
        BillingService service = new BillingService(
                projectRepository, organizationRepository, invoiceRepository, featureFlagRepository);

        ProjectEntity project = new ProjectEntity();
        project.setId("proj-1");
        project.setOrgId("org-1");

        OrganizationEntity org = new OrganizationEntity();
        org.setId("org-1");
        org.setPlan("pro");

        when(projectRepository.findById("proj-1")).thenReturn(Optional.of(project));
        when(organizationRepository.findById("org-1")).thenReturn(Optional.of(org));
        when(organizationRepository.save(any(OrganizationEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.findByOrgIdOrderByCreatedAtDesc("org-1")).thenReturn(List.of());
        when(featureFlagRepository.findByProjectId("proj-1")).thenReturn(List.of());

        PaymentMethodUpdateRequest req = new PaymentMethodUpdateRequest();
        req.setPaymentType("upi");
        req.setUpiId("demo@okaxis");
        req.setBillingEmail("demo@flagflow.dev");

        BillingSummaryResponse res = service.updatePaymentMethod("proj-1", req);

        assertNotNull(res.getPaymentMethod());
        assertEquals("upi", res.getPaymentMethod().getType());
        assertEquals("de***@okaxis", res.getPaymentMethod().getLast4());
    }

    @Test
    void cancelSubscription_downgradesToHobbyFree() {
        BillingService service = new BillingService(
                projectRepository, organizationRepository, invoiceRepository, featureFlagRepository);

        ProjectEntity project = new ProjectEntity();
        project.setId("proj-1");
        project.setOrgId("org-1");

        OrganizationEntity org = new OrganizationEntity();
        org.setId("org-1");
        org.setPlan("pro");
        org.setSubscriptionStatus("active");

        when(projectRepository.findById("proj-1")).thenReturn(Optional.of(project));
        when(organizationRepository.findById("org-1")).thenReturn(Optional.of(org));
        when(organizationRepository.save(any(OrganizationEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(invoiceRepository.findByOrgIdOrderByCreatedAtDesc("org-1")).thenReturn(List.of());
        when(featureFlagRepository.findByProjectId("proj-1")).thenReturn(List.of());

        BillingSummaryResponse res = service.cancelSubscription("proj-1");

        assertEquals("hobby", res.getPlan());
        assertEquals("free", res.getSubscriptionStatus());
        assertEquals(0L, res.getPriceCents());
        assertNull(res.getNextBillingDate());
    }
}
