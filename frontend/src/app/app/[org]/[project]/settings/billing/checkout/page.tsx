"use client";
import { Suspense, useState, useEffect } from "react";
import Link from "next/link";
import { useSearchParams, useRouter } from "next/navigation";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import {
  ArrowLeft,
  CheckCircle2,
  CreditCard,
  Download,
  Lock,
  ShieldCheck,
  Smartphone,
  Sparkles,
} from "lucide-react";
import { toast } from "sonner";
import { cn } from "@/lib/utils";
import { apiFetch, getAuthUser } from "@/lib/api";
import { downloadFlagFlowInvoicePdf } from "@/lib/invoice-pdf";

const PLAN_CATALOG = {
  pro: {
    id: "pro",
    name: "Pro",
    monthlyUsd: 49,
    features: [
      "Unlimited feature flags",
      "1,000,000 evaluations / month",
      "Attribute targeting & deterministic rollouts",
      "90-day audit logs & CSV export",
      "Zero-downtime API key rotation",
    ],
  },
  enterprise: {
    id: "enterprise",
    name: "Enterprise",
    monthlyUsd: 199,
    features: [
      "Unlimited projects & team members",
      "10,000,000 evaluations / month",
      "Dedicated Redis rate-limit budgets",
      "2-year compliance audit log",
      "99.99% uptime SLA",
    ],
  },
} as const;

type PaidPlanId = keyof typeof PLAN_CATALOG;

function formatCardInput(value: string) {
  const digits = value.replace(/\D/g, "").slice(0, 16);
  return digits.replace(/(\d{4})(?=\d)/g, "$1 ");
}

function formatExpiryInput(value: string) {
  const digits = value.replace(/\D/g, "").slice(0, 4);
  if (digits.length >= 3) {
    return `${digits.slice(0, 2)}/${digits.slice(2)}`;
  }
  return digits;
}

function detectCardBrand(digits: string) {
  if (digits.startsWith("4")) return "Visa";
  if (/^5[1-5]/.test(digits)) return "Mastercard";
  if (/^3[47]/.test(digits)) return "Amex";
  return "Card";
}

function CheckoutContent() {
  const searchParams = useSearchParams();
  const router = useRouter();
  const queryClient = useQueryClient();

  const initialPlanParam = searchParams.get("plan");
  const initialCycleParam = searchParams.get("cycle");

  const [selectedPlan, setSelectedPlan] = useState<PaidPlanId>(
    initialPlanParam === "enterprise" ? "enterprise" : "pro"
  );
  const [billingCycle, setBillingCycle] = useState<"monthly" | "yearly">(
    initialCycleParam === "yearly" ? "yearly" : "monthly"
  );
  const [paymentType, setPaymentType] = useState<"card" | "upi">("card");

  const [cardholderName, setCardholderName] = useState("");
  const [billingCompany, setBillingCompany] = useState("");
  const [billingEmail, setBillingEmail] = useState("");
  const [billingAddress, setBillingAddress] = useState("");
  const [billingCity, setBillingCity] = useState("");
  const [billingState, setBillingState] = useState("");
  const [billingPostalCode, setBillingPostalCode] = useState("");
  const [billingCountry, setBillingCountry] = useState("");
  const [taxId, setTaxId] = useState("");
  const [cardNumber, setCardNumber] = useState("");
  const [cardExpiry, setCardExpiry] = useState("");
  const [cardCvc, setCardCvc] = useState("");
  const [upiId, setUpiId] = useState("");
  const [completedReceipt, setCompletedReceipt] = useState<any>(null);

  const [authUser, setAuthUser] = useState<any>(null);

  useEffect(() => {
    const user = getAuthUser();
    setAuthUser(user);
    if (user?.name) setCardholderName(user.name);
    if (user?.username) setBillingEmail(user.username);
  }, []);

  const projectId = authUser?.projectId || "default";
  const orgSlug = authUser?.orgSlug || "demo";
  const projectSlug = authUser?.projectSlug || "web-app";
  const billingHref = `/app/${orgSlug}/${projectSlug}/settings/billing`;

  const planInfo = PLAN_CATALOG[selectedPlan];
  const baseTotal = billingCycle === "yearly" ? planInfo.monthlyUsd * 12 : planInfo.monthlyUsd;
  const discountAmount = billingCycle === "yearly" ? baseTotal * 0.2 : 0;
  const finalTotal = baseTotal - discountAmount;

  const checkoutMutation = useMutation({
    mutationFn: (payload: any) =>
      apiFetch(`/projects/${projectId}/billing/checkout`, {
        method: "POST",
        body: JSON.stringify(payload),
      }),
    onSuccess: (data) => {
      queryClient.invalidateQueries({ queryKey: ["billing", projectId] });
      setCompletedReceipt(data);
      toast.success(`Payment successful! ${planInfo.name} plan is now active.`);
    },
    onError: (err: any) => {
      toast.error(err.message || "Payment failed. Please verify your details.");
    },
  });

  const fillTestDetails = () => {
    if (!cardholderName) setCardholderName("Demo User");
    if (!billingEmail) setBillingEmail("demo@flagflow.dev");
    if (!billingCompany) setBillingCompany("Acme Labs Pvt. Ltd.");
    if (!billingAddress) setBillingAddress("42 Residency Road, Koramangala");
    if (!billingCity) setBillingCity("Bengaluru");
    if (!billingState) setBillingState("Karnataka");
    if (!billingPostalCode) setBillingPostalCode("560034");
    if (!billingCountry) setBillingCountry("India");
    if (!taxId) setTaxId("29ABCDE1234F1Z5");

    if (paymentType === "card") {
      setCardNumber("4242 4242 4242 4242");
      setCardExpiry("12/28");
      setCardCvc("424");
      toast.info("Test Visa 4242 & billing address filled");
    } else {
      setUpiId("demo@upi");
      toast.info("Test UPI ID & billing address filled");
    }
  };

  const handlePay = (e: React.FormEvent) => {
    e.preventDefault();
    if (!cardholderName.trim() || !billingEmail.trim()) {
      toast.error("Please enter your billing name and email");
      return;
    }
    if (!billingAddress.trim() || !billingCity.trim() || !billingCountry.trim()) {
      toast.error("Please enter your billing address, city, and country");
      return;
    }

    const addressPayload = {
      cardholderName: cardholderName.trim(),
      billingCompany: billingCompany.trim(),
      billingEmail: billingEmail.trim(),
      billingAddress: billingAddress.trim(),
      billingCity: billingCity.trim(),
      billingState: billingState.trim(),
      billingPostalCode: billingPostalCode.trim(),
      billingCountry: billingCountry.trim(),
      taxId: taxId.trim(),
    };

    if (paymentType === "upi") {
      if (!upiId.includes("@")) {
        toast.error("Please enter a valid UPI ID (e.g. name@upi)");
        return;
      }
      checkoutMutation.mutate({
        plan: selectedPlan,
        billingCycle,
        paymentType: "upi",
        upiId: upiId.trim(),
        ...addressPayload,
      });
      return;
    }

    const digits = cardNumber.replace(/\D/g, "");
    if (digits.length < 13) {
      toast.error("Please enter a valid card number");
      return;
    }
    if (!/^(0[1-9]|1[0-2])\/\d{2}$/.test(cardExpiry)) {
      toast.error("Please enter expiry in MM/YY format");
      return;
    }
    if (cardCvc.replace(/\D/g, "").length < 3) {
      toast.error("Please enter a valid 3 or 4 digit CVC");
      return;
    }

    // Security: never send full PAN or CVC to backend; only brand + last4 + expiry
    checkoutMutation.mutate({
      plan: selectedPlan,
      billingCycle,
      paymentType: "card",
      cardBrand: detectCardBrand(digits),
      cardLast4: digits.slice(-4),
      cardExpiry,
      ...addressPayload,
    });
  };

  const handleDownloadReceipt = () => {
    const inv = completedReceipt?.latestInvoice;
    if (!inv) return;
    downloadFlagFlowInvoicePdf({
      ...inv,
      orgName: completedReceipt.orgName,
    });
  };

  if (completedReceipt) {
    const inv = completedReceipt.latestInvoice;
    return (
      <div className="max-w-lg mx-auto py-8">
        <div
          className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] p-8 text-center space-y-5"
          style={{ boxShadow: "var(--shadow-4)" }}
        >
          <div className="w-12 h-12 rounded-full bg-[var(--success-soft)] text-[var(--success)] flex items-center justify-center mx-auto">
            <CheckCircle2 className="w-6 h-6" />
          </div>
          <div>
            <h1 className="display-sm text-[var(--ink)]">Payment Confirmed</h1>
            <p className="body-sm text-[var(--mute)] mt-1">
              Your workspace has been upgraded to <strong className="text-[var(--ink)]">{completedReceipt.planDisplayName}</strong> ({completedReceipt.billingCycle}).
            </p>
          </div>

          {inv && (
            <div className="rounded-lg border border-[var(--hairline)] bg-[var(--canvas-soft)] p-4 text-left space-y-2 text-[13px]">
              <div className="flex justify-between">
                <span className="text-[var(--mute)]">Invoice</span>
                <span className="font-mono font-medium text-[var(--ink)]">{inv.invoiceNumber}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--mute)]">Payment Method</span>
                <span className="text-[var(--ink)]">{inv.paymentMethodSummary}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--mute)]">Amount Paid</span>
                <span className="font-mono font-semibold text-[var(--ink)]">
                  ${((inv.amountCents || 0) / 100).toFixed(2)} USD
                </span>
              </div>
            </div>
          )}

          <div className="flex items-center gap-3 pt-2">
            <button type="button" onClick={handleDownloadReceipt} className="btn-secondary flex-1">
              <Download className="w-4 h-4" /> Download PDF Invoice
            </button>
            <button type="button" onClick={() => router.push(billingHref)} className="btn-primary flex-1">
              Back to Billing
            </button>
          </div>
        </div>
      </div>
    );
  }

  const cardDigits = cardNumber.replace(/\D/g, "");
  const cardBrand = cardDigits.length > 0 ? detectCardBrand(cardDigits) : null;

  return (
    <div className="max-w-5xl mx-auto space-y-6 pb-12" style={{ fontFamily: "var(--font-sans)" }}>
      <div>
        <Link
          href={billingHref}
          className="inline-flex items-center gap-1.5 text-[13px] text-[var(--mute)] hover:text-[var(--ink)] mb-3 transition-colors no-underline"
        >
          <ArrowLeft className="w-3.5 h-3.5" /> Back to Billing
        </Link>
        <div className="flex items-center justify-between flex-wrap gap-3">
          <div>
            <h1 className="display-sm text-[var(--ink)]">Complete Your Upgrade</h1>
            <p className="body-sm text-[var(--mute)] mt-0.5">
              Secure checkout · Instant plan activation · Cancel anytime.
            </p>
          </div>
          <button type="button" onClick={fillTestDetails} className="btn-secondary-sm">
            <Sparkles className="w-3.5 h-3.5 text-[var(--link)]" />
            {paymentType === "card" ? "Fill Test Card (4242)" : "Fill Test UPI"}
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left: Payment Form */}
        <form
          onSubmit={handlePay}
          className="lg:col-span-7 rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] p-6 space-y-5"
          style={{ boxShadow: "var(--shadow-2)" }}
        >
          {/* Plan & Cycle Quick Selector */}
          <div className="grid grid-cols-2 gap-3 pb-4 border-b border-[var(--hairline)]">
            <div>
              <label className="block text-[12px] font-medium text-[var(--mute)] mb-1.5">Selected Plan</label>
              <select
                value={selectedPlan}
                onChange={(e) => setSelectedPlan(e.target.value as PaidPlanId)}
                className="form-input"
              >
                <option value="pro">Pro ($49/mo)</option>
                <option value="enterprise">Enterprise ($199/mo)</option>
              </select>
            </div>
            <div>
              <label className="block text-[12px] font-medium text-[var(--mute)] mb-1.5">Billing Cycle</label>
              <select
                value={billingCycle}
                onChange={(e) => setBillingCycle(e.target.value as "monthly" | "yearly")}
                className="form-input"
              >
                <option value="monthly">Monthly</option>
                <option value="yearly">Yearly (Save 20%)</option>
              </select>
            </div>
          </div>

          {/* Payment Method Switch */}
          <div>
            <label className="block text-[12px] font-medium text-[var(--ink)] mb-2">Payment Method</label>
            <div className="grid grid-cols-2 gap-3">
              <button
                type="button"
                onClick={() => setPaymentType("card")}
                className={cn(
                  "flex items-center justify-center gap-2 h-11 rounded-md border text-[13px] font-medium transition-colors cursor-pointer",
                  paymentType === "card"
                    ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--link-deep)]"
                    : "border-[var(--hairline)] text-[var(--mute)] hover:text-[var(--ink)]"
                )}
              >
                <CreditCard className="w-4 h-4" /> Credit / Debit Card
              </button>
              <button
                type="button"
                onClick={() => setPaymentType("upi")}
                className={cn(
                  "flex items-center justify-center gap-2 h-11 rounded-md border text-[13px] font-medium transition-colors cursor-pointer",
                  paymentType === "upi"
                    ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--link-deep)]"
                    : "border-[var(--hairline)] text-[var(--mute)] hover:text-[var(--ink)]"
                )}
              >
                <Smartphone className="w-4 h-4" /> UPI Instant Pay
              </button>
            </div>
          </div>

          {/* Billing Contact & Address */}
          <div className="space-y-4 pt-2 border-t border-[var(--hairline)]">
            <p className="text-[12px] font-semibold uppercase tracking-wider text-[var(--mute)]">
              Billing Details (Shown on PDF Invoice)
            </p>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label htmlFor="pay-name" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  Full Name *
                </label>
                <input
                  id="pay-name"
                  value={cardholderName}
                  onChange={(e) => setCardholderName(e.target.value)}
                  placeholder="Jane Doe"
                  className="form-input"
                  required
                />
              </div>
              <div>
                <label htmlFor="pay-company" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  Company / Organization
                </label>
                <input
                  id="pay-company"
                  value={billingCompany}
                  onChange={(e) => setBillingCompany(e.target.value)}
                  placeholder="Acme Labs Pvt. Ltd."
                  className="form-input"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label htmlFor="pay-email" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  Receipt Email *
                </label>
                <input
                  id="pay-email"
                  type="email"
                  value={billingEmail}
                  onChange={(e) => setBillingEmail(e.target.value)}
                  placeholder="billing@company.dev"
                  className="form-input"
                  required
                />
              </div>
              <div>
                <label htmlFor="pay-tax" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  GST / VAT / Tax ID (Optional)
                </label>
                <input
                  id="pay-tax"
                  value={taxId}
                  onChange={(e) => setTaxId(e.target.value)}
                  placeholder="29ABCDE1234F1Z5"
                  className="form-input font-mono"
                />
              </div>
            </div>

            <div>
              <label htmlFor="pay-address" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                Street Address *
              </label>
              <input
                id="pay-address"
                value={billingAddress}
                onChange={(e) => setBillingAddress(e.target.value)}
                placeholder="42 Residency Road, Koramangala"
                className="form-input"
                required
              />
            </div>

            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
              <div>
                <label htmlFor="pay-city" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  City *
                </label>
                <input
                  id="pay-city"
                  value={billingCity}
                  onChange={(e) => setBillingCity(e.target.value)}
                  placeholder="Bengaluru"
                  className="form-input"
                  required
                />
              </div>
              <div>
                <label htmlFor="pay-state" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  State
                </label>
                <input
                  id="pay-state"
                  value={billingState}
                  onChange={(e) => setBillingState(e.target.value)}
                  placeholder="Karnataka"
                  className="form-input"
                />
              </div>
              <div>
                <label htmlFor="pay-zip" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  Postal Code
                </label>
                <input
                  id="pay-zip"
                  value={billingPostalCode}
                  onChange={(e) => setBillingPostalCode(e.target.value)}
                  placeholder="560034"
                  className="form-input font-mono"
                />
              </div>
              <div>
                <label htmlFor="pay-country" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                  Country *
                </label>
                <input
                  id="pay-country"
                  value={billingCountry}
                  onChange={(e) => setBillingCountry(e.target.value)}
                  placeholder="India"
                  className="form-input"
                  required
                />
              </div>
            </div>
          </div>

          {/* Card or UPI Fields */}
          {paymentType === "card" ? (
            <div className="space-y-4">
              <div>
                <div className="flex items-center justify-between mb-1.5">
                  <label htmlFor="pay-card" className="text-[12px] font-medium text-[var(--ink)]">
                    Card Number
                  </label>
                  {cardBrand && (
                    <span className="text-[11px] font-mono font-medium text-[var(--link)]">{cardBrand}</span>
                  )}
                </div>
                <input
                  id="pay-card"
                  inputMode="numeric"
                  value={cardNumber}
                  onChange={(e) => setCardNumber(formatCardInput(e.target.value))}
                  placeholder="4242 4242 4242 4242"
                  className="form-input font-mono"
                  required
                />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label htmlFor="pay-expiry" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                    Expiry (MM/YY)
                  </label>
                  <input
                    id="pay-expiry"
                    inputMode="numeric"
                    value={cardExpiry}
                    onChange={(e) => setCardExpiry(formatExpiryInput(e.target.value))}
                    placeholder="12/28"
                    className="form-input font-mono"
                    required
                  />
                </div>
                <div>
                  <label htmlFor="pay-cvc" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                    CVC
                  </label>
                  <input
                    id="pay-cvc"
                    type="password"
                    inputMode="numeric"
                    maxLength={4}
                    value={cardCvc}
                    onChange={(e) => setCardCvc(e.target.value.replace(/\D/g, "").slice(0, 4))}
                    placeholder="424"
                    className="form-input font-mono"
                    required
                  />
                </div>
              </div>
            </div>
          ) : (
            <div>
              <label htmlFor="pay-upi" className="block text-[12px] font-medium text-[var(--ink)] mb-1.5">
                UPI ID
              </label>
              <input
                id="pay-upi"
                value={upiId}
                onChange={(e) => setUpiId(e.target.value)}
                placeholder="yourname@okaxis"
                className="form-input font-mono"
                required
              />
            </div>
          )}

          <button
            type="submit"
            disabled={checkoutMutation.isPending}
            className="btn-primary w-full h-11 text-[14px]"
          >
            <Lock className="w-4 h-4" />
            {checkoutMutation.isPending
              ? "Processing payment..."
              : `Pay $${finalTotal.toFixed(2)} & Activate ${planInfo.name}`}
          </button>

          <p className="text-[11px] text-[var(--mute)] text-center flex items-center justify-center gap-1.5">
            <ShieldCheck className="w-3.5 h-3.5 text-[var(--success)]" />
            Raw card numbers and CVC are never stored on the server — only masked last 4 digits are saved.
          </p>
        </form>

        {/* Right: Order Summary */}
        <div
          className="lg:col-span-5 rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] p-6 space-y-5"
          style={{ boxShadow: "var(--shadow-2)" }}
        >
          <div>
            <p className="caption-mono text-[var(--link)] mb-1">Order Summary</p>
            <h2 className="text-[18px] font-semibold text-[var(--ink)]">
              FlagFlow {planInfo.name} Plan
            </h2>
            <p className="text-[12px] text-[var(--mute)] capitalize mt-0.5">
              Billed {billingCycle}
            </p>
          </div>

          <div className="space-y-2.5 pt-4 border-t border-[var(--hairline)] text-[13px]">
            <div className="flex justify-between">
              <span className="text-[var(--body)]">
                {planInfo.name} ({billingCycle === "yearly" ? "12 months" : "1 month"})
              </span>
              <span className="font-mono text-[var(--ink)]">${baseTotal.toFixed(2)}</span>
            </div>
            {discountAmount > 0 && (
              <div className="flex justify-between text-[var(--success-deep)]">
                <span>Annual discount (20%)</span>
                <span className="font-mono">-${discountAmount.toFixed(2)}</span>
              </div>
            )}
            <div className="flex justify-between">
              <span className="text-[var(--mute)]">Tax</span>
              <span className="font-mono text-[var(--ink)]">$0.00</span>
            </div>
            <div className="pt-3 border-t border-[var(--hairline)] flex justify-between items-baseline">
              <span className="font-semibold text-[var(--ink)]">Total due today</span>
              <span className="text-[22px] font-bold font-mono text-[var(--ink)]">
                ${finalTotal.toFixed(2)}
              </span>
            </div>
          </div>

          <div className="pt-4 border-t border-[var(--hairline)] space-y-2">
            <p className="text-[12px] font-medium text-[var(--ink)] mb-2">Included in {planInfo.name}:</p>
            {planInfo.features.map((f) => (
              <div key={f} className="flex items-start gap-2 text-[12.5px] text-[var(--body)]">
                <CheckCircle2 className="w-3.5 h-3.5 text-[var(--success)] shrink-0 mt-0.5" />
                <span>{f}</span>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

export default function BillingCheckoutPage() {
  return (
    <Suspense
      fallback={
        <div className="max-w-5xl mx-auto py-12 text-center text-[13px] text-[var(--mute)]">
          Loading checkout...
        </div>
      }
    >
      <CheckoutContent />
    </Suspense>
  );
}
