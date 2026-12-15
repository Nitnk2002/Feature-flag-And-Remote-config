"use client";
import { useState, useEffect } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import {
  CreditCard,
  CheckCircle2,
  Zap,
  Download,
  Receipt,
  X,
  ArrowRight,
  ShieldCheck,
} from "lucide-react";
import { toast } from "sonner";
import { cn } from "@/lib/utils";
import { apiFetch, getAuthUser } from "@/lib/api";
import { downloadFlagFlowInvoicePdf } from "@/lib/invoice-pdf";

interface BillingPlan {
  id: "hobby" | "pro" | "enterprise";
  name: string;
  monthlyUsd: number;
  description: string;
  features: string[];
}

const PLANS: BillingPlan[] = [
  {
    id: "hobby",
    name: "Hobby",
    monthlyUsd: 0,
    description: "For personal projects and small teams getting started.",
    features: [
      "Up to 5 feature flags",
      "10,000 evaluations / month",
      "3 environments (Dev, Preview, Prod)",
      "7-day audit log",
      "SHA-256 hashed API keys",
    ],
  },
  {
    id: "pro",
    name: "Pro",
    monthlyUsd: 49,
    description: "For growing engineering teams shipping daily with targeting.",
    features: [
      "Unlimited feature flags",
      "1,000,000 evaluations / month",
      "Attribute targeting & rollouts",
      "90-day audit log & CSV export",
      "Zero-downtime API key rotation",
      "Priority email support",
    ],
  },
  {
    id: "enterprise",
    name: "Enterprise",
    monthlyUsd: 199,
    description: "For high-scale organizations with strict security & volume needs.",
    features: [
      "Unlimited projects & members",
      "10,000,000 evaluations / month",
      "Dedicated Redis rate-limit budgets",
      "2-year compliance audit log",
      "Self-hosted Docker / K8s support",
      "99.99% uptime SLA",
    ],
  },
];

function formatCurrency(cents: number) {
  return `$${(cents / 100).toFixed(2)}`;
}

export default function BillingPage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [isClient, setIsClient] = useState(false);
  const [billingCycle, setBillingCycle] = useState<"monthly" | "yearly">("monthly");
  const [showPaymentModal, setShowPaymentModal] = useState(false);

  useEffect(() => {
    setIsClient(true);
  }, []);

  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";
  const orgSlug = authUser?.orgSlug || "demo";
  const projectSlug = authUser?.projectSlug || "web-app";
  const checkoutBase = `/app/${orgSlug}/${projectSlug}/settings/billing/checkout`;

  const { data: billing, isLoading } = useQuery({
    queryKey: ["billing", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/billing`),
    enabled: !!authUser,
  });

  const cancelMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/projects/${projectId}/billing/cancel`, {
        method: "POST",
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["billing", projectId] });
      toast.success("Plan downgraded to Hobby (Free).");
    },
    onError: (err: any) => toast.error(err.message || "Failed to downgrade plan"),
  });

  const updatePaymentMutation = useMutation({
    mutationFn: (payload: any) =>
      apiFetch(`/projects/${projectId}/billing/payment-method`, {
        method: "PUT",
        body: JSON.stringify(payload),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["billing", projectId] });
      setShowPaymentModal(false);
      toast.success("Payment method updated.");
    },
    onError: (err: any) => toast.error(err.message || "Failed to update payment method"),
  });

  if (!isClient) return null;

  const currentPlanId = (billing?.plan || "hobby") as "hobby" | "pro" | "enterprise";
  const requestLimit = billing?.monthlyRequestLimit || 10000;
  const currentRequests = billing?.currentMonthlyRequests || 0;
  const usagePct = Math.min(100, Math.round((currentRequests / Math.max(1, requestLimit)) * 100));
  const invoices = billing?.invoices || [];

  const handlePlanAction = (plan: BillingPlan) => {
    if (plan.id === currentPlanId && (plan.id === "hobby" || billing?.billingCycle === billingCycle)) {
      return;
    }
    if (plan.id === "hobby") {
      if (confirm("Downgrade to the free Hobby plan? Your paid subscription will be canceled.")) {
        cancelMutation.mutate();
      }
      return;
    }
    router.push(`${checkoutBase}?plan=${plan.id}&cycle=${billingCycle}`);
  };

  return (
    <div className="max-w-5xl mx-auto space-y-8 pb-12" style={{ fontFamily: "var(--font-sans)" }}>
      {/* Header */}
      <div className="flex items-center justify-between flex-wrap gap-4">
        <div>
          <h1 className="display-sm text-[var(--ink)]">Billing & Subscription</h1>
          <p className="body-sm text-[var(--mute)] mt-0.5">
            Manage your workspace plan, usage limits, payment method, and invoices.
          </p>
        </div>
        {currentPlanId !== "enterprise" && (
          <Link href={`${checkoutBase}?plan=${currentPlanId === "hobby" ? "pro" : "enterprise"}&cycle=${billingCycle}`}>
            <button className="btn-primary-sm h-9 px-4 group">
              Upgrade Plan
              <ArrowRight className="w-3.5 h-3.5 transition-transform group-hover:translate-x-[2px]" />
            </button>
          </Link>
        )}
      </div>

      {/* Current Plan & Payment Method */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        <div className="lg:col-span-2 rounded-xl border border-[var(--link-border)] bg-[var(--canvas)] overflow-hidden" style={{ boxShadow: "var(--shadow-2)" }}>
          <div className="px-6 py-4 border-b border-[var(--hairline)] flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Zap className="w-4 h-4 text-[var(--link)]" />
              <h2 className="text-[14px] font-semibold text-[var(--ink)]">
                Current Plan: {isLoading ? "Loading..." : billing?.planDisplayName || "Hobby (Free)"}
              </h2>
            </div>
            <span className="px-2.5 py-0.5 rounded-md bg-[var(--success-soft)] border border-[var(--success-border)] text-[var(--success-deep)] text-[11px] font-medium uppercase">
              {billing?.subscriptionStatus || "free"}
            </span>
          </div>

          <div className="p-6 space-y-5">
            <p className="text-[14px] text-[var(--body)]">
              {currentPlanId === "hobby" ? (
                <>
                  You are currently on the <strong className="text-[var(--ink)]">Hobby (Free)</strong> plan. Upgrade anytime for higher evaluation limits and advanced targeting.
                </>
              ) : (
                <>
                  You are on the <strong className="text-[var(--ink)]">{billing?.planDisplayName}</strong> ({billing?.billingCycle}) plan at{" "}
                  <strong className="text-[var(--ink)]">{formatCurrency(billing?.priceCents || 0)}</strong>.
                  {billing?.nextBillingDate && (
                    <>
                      {" "}Next billing date:{" "}
                      <strong className="text-[var(--ink)]">
                        {new Date(billing.nextBillingDate).toLocaleDateString("en-US", {
                          month: "long",
                          day: "numeric",
                          year: "numeric",
                        })}
                      </strong>
                      .
                    </>
                  )}
                </>
              )}
            </p>

            {/* Real Usage Bar */}
            <div className="space-y-2">
              <div className="flex items-center justify-between text-[13px]">
                <span className="text-[var(--mute)]">Monthly Flag Evaluations</span>
                <span className="text-[var(--ink)] font-mono font-medium">
                  {currentRequests.toLocaleString()} / {requestLimit.toLocaleString()}
                </span>
              </div>
              <div className="h-2 rounded-full bg-[var(--canvas-soft-2)] overflow-hidden">
                <div
                  className="h-full bg-[var(--link)] rounded-full transition-all duration-500"
                  style={{ width: `${Math.max(usagePct, currentRequests > 0 ? 2 : 0)}%` }}
                />
              </div>
              <p className="text-[12px] text-[var(--mute)]">
                {usagePct}% of monthly evaluation quota used.
              </p>
            </div>
          </div>
        </div>

        {/* Saved Payment Method */}
        <div className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden flex flex-col" style={{ boxShadow: "var(--shadow-2)" }}>
          <div className="px-5 py-4 border-b border-[var(--hairline)] flex items-center justify-between">
            <h2 className="text-[14px] font-semibold text-[var(--ink)]">Payment Method</h2>
            <ShieldCheck className="w-4 h-4 text-[var(--success)]" />
          </div>
          <div className="p-5 flex-1 flex flex-col justify-center items-center text-center space-y-3">
            <div className="w-11 h-11 rounded-full bg-[var(--canvas-soft-2)] border border-[var(--hairline)] flex items-center justify-center">
              <CreditCard className="w-5 h-5 text-[var(--ink)]" strokeWidth={1.5} />
            </div>
            {billing?.paymentMethod ? (
              <div>
                <p className="text-[14px] font-medium text-[var(--ink)]">
                  {billing.paymentMethod.type === "upi"
                    ? `UPI · ${billing.paymentMethod.last4}`
                    : `${billing.paymentMethod.brand} ending in •••• ${billing.paymentMethod.last4}`}
                </p>
                {billing.paymentMethod.expiry && (
                  <p className="text-[12px] text-[var(--mute)] mt-0.5">
                    Expires {billing.paymentMethod.expiry}
                  </p>
                )}
                {billing.paymentMethod.billingEmail && (
                  <p className="text-[11px] text-[var(--mute)] mt-0.5">
                    {billing.paymentMethod.billingEmail}
                  </p>
                )}
              </div>
            ) : (
              <div>
                <p className="text-[13px] font-medium text-[var(--ink)]">No payment method saved</p>
                <p className="text-[12px] text-[var(--mute)] mt-0.5">Add a card or UPI for paid plans.</p>
              </div>
            )}
            <button
              type="button"
              onClick={() => setShowPaymentModal(true)}
              className="btn-secondary-sm mt-1"
            >
              {billing?.paymentMethod ? "Update Payment Method" : "Add Payment Method"}
            </button>
          </div>
        </div>
      </div>

      {/* Pricing Plans */}
      <div className="pt-2">
        <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 mb-6">
          <div>
            <h2 className="display-sm text-[var(--ink)]">Plans</h2>
            <p className="body-sm text-[var(--mute)] mt-0.5">
              Switch plans anytime. Yearly billing includes a 20% discount.
            </p>
          </div>

          <div className="inline-flex items-center p-1 bg-[var(--canvas)] border border-[var(--hairline)] rounded-lg self-start">
            <button
              type="button"
              onClick={() => setBillingCycle("monthly")}
              className={cn(
                "px-3.5 py-1.5 rounded-md text-[13px] font-medium transition-colors cursor-pointer",
                billingCycle === "monthly"
                  ? "bg-[var(--link-bg-soft)] text-[var(--link-deep)]"
                  : "text-[var(--mute)] hover:text-[var(--ink)]"
              )}
            >
              Monthly
            </button>
            <button
              type="button"
              onClick={() => setBillingCycle("yearly")}
              className={cn(
                "px-3.5 py-1.5 rounded-md text-[13px] font-medium transition-colors flex items-center gap-2 cursor-pointer",
                billingCycle === "yearly"
                  ? "bg-[var(--link-bg-soft)] text-[var(--link-deep)]"
                  : "text-[var(--mute)] hover:text-[var(--ink)]"
              )}
            >
              Yearly
              <span className="px-1.5 py-0.5 rounded text-[10px] bg-[var(--success-soft)] text-[var(--success-deep)] border border-[var(--success-border)]">
                Save 20%
              </span>
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
          {PLANS.map((plan) => {
            const isCurrent =
              plan.id === currentPlanId &&
              (plan.id === "hobby" || billing?.billingCycle === billingCycle);
            const effectiveMonthly =
              billingCycle === "yearly" && plan.monthlyUsd > 0
                ? (plan.monthlyUsd * 0.8).toFixed(2).replace(/\.00$/, "")
                : plan.monthlyUsd;

            const buttonLabel = isCurrent
              ? "Current Plan"
              : plan.id === "hobby"
                ? "Downgrade to Free"
                : plan.id === currentPlanId
                  ? `Switch to ${billingCycle}`
                  : `Choose ${plan.name}`;

            return (
              <div
                key={plan.id}
                className={cn(
                  "relative rounded-xl border bg-[var(--canvas)] p-6 flex flex-col transition-all hover:-translate-y-0.5",
                  plan.id === currentPlanId
                    ? "border-[var(--link)] shadow-[var(--shadow-4)]"
                    : "border-[var(--hairline)] hover:border-[var(--hairline-strong)]"
                )}
              >
                {plan.id === currentPlanId && (
                  <div className="absolute -top-3 left-5 px-2.5 py-0.5 bg-[var(--link)] rounded-full text-[10px] font-semibold text-white uppercase tracking-wider">
                    Active Plan
                  </div>
                )}

                <div className="mb-5">
                  <h3 className="text-[17px] font-semibold text-[var(--ink)] mb-1">{plan.name}</h3>
                  <div className="flex items-baseline gap-1 mb-2">
                    <span className="text-3xl font-bold text-[var(--ink)] font-mono">
                      ${effectiveMonthly}
                    </span>
                    <span className="text-[13px] text-[var(--mute)]">/ mo</span>
                  </div>
                  {billingCycle === "yearly" && plan.monthlyUsd > 0 && (
                    <p className="text-[11px] font-mono text-[var(--success-deep)] mb-2">
                      Billed ${(plan.monthlyUsd * 12 * 0.8).toFixed(2)} annually
                    </p>
                  )}
                  <p className="text-[13px] text-[var(--mute)] min-h-[38px]">{plan.description}</p>
                </div>

                <div className="flex-1 space-y-2.5 mb-6">
                  {plan.features.map((feature) => (
                    <div key={feature} className="flex items-start gap-2">
                      <CheckCircle2 className="w-4 h-4 text-[var(--success)] shrink-0 mt-0.5" />
                      <span className="text-[13px] text-[var(--body)]">{feature}</span>
                    </div>
                  ))}
                </div>

                <button
                  type="button"
                  disabled={isCurrent || cancelMutation.isPending}
                  onClick={() => handlePlanAction(plan)}
                  className={cn(
                    "w-full h-10 rounded-md text-[13.5px] font-medium transition-all",
                    isCurrent
                      ? "bg-[var(--canvas-soft-2)] text-[var(--mute)] cursor-default border border-[var(--hairline)]"
                      : plan.id === "hobby"
                        ? "btn-secondary w-full"
                        : "btn-primary w-full"
                  )}
                >
                  {buttonLabel}
                </button>
              </div>
            );
          })}
        </div>
      </div>

      {/* Billing History / Invoices */}
      <div className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden" style={{ boxShadow: "var(--shadow-2)" }}>
        <div className="px-5 py-4 border-b border-[var(--hairline)] flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Receipt className="w-4 h-4 text-[var(--mute)]" />
            <h2 className="text-[14px] font-semibold text-[var(--ink)]">Invoices & Payment History</h2>
          </div>
          <span className="text-[12px] text-[var(--mute)] font-mono">{invoices.length} invoice(s)</span>
        </div>

        {invoices.length === 0 ? (
          <div className="px-5 py-10 text-center text-[13px] text-[var(--mute)]">
            No invoices yet. Upgrade to Pro or Enterprise to generate your first receipt.
          </div>
        ) : (
          <div className="divide-y divide-[var(--hairline)]">
            {invoices.map((inv: any) => (
              <div
                key={inv.id || inv.invoiceNumber}
                className="flex items-center justify-between gap-4 px-5 py-3.5 flex-wrap hover:bg-[var(--canvas-soft)] transition-colors"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="text-[13px] font-mono font-medium text-[var(--ink)]">
                      {inv.invoiceNumber}
                    </span>
                    <span className="px-2 py-0.5 rounded text-[10px] font-medium bg-[var(--success-soft)] text-[var(--success-deep)] border border-[var(--success-border)]">
                      {inv.status}
                    </span>
                  </div>
                  <div className="text-[12px] text-[var(--mute)] mt-0.5 capitalize">
                    {inv.plan} ({inv.billingCycle}) · {inv.paymentMethodSummary} ·{" "}
                    {inv.createdAt ? new Date(inv.createdAt).toLocaleDateString() : ""}
                  </div>
                </div>

                <div className="flex items-center gap-4">
                  <span className="text-[14px] font-mono font-semibold text-[var(--ink)]">
                    {formatCurrency(inv.amountCents || 0)}
                  </span>
                  <button
                    type="button"
                    onClick={() => downloadFlagFlowInvoicePdf({ ...inv, orgName: billing?.orgName })}
                    className="btn-secondary-sm"
                  >
                    <Download className="w-3.5 h-3.5" /> PDF Invoice
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Update Payment Method Modal */}
      {showPaymentModal && (
        <UpdatePaymentMethodModal
          initial={billing?.paymentMethod}
          defaultEmail={authUser?.username || ""}
          defaultName={authUser?.name || ""}
          isSaving={updatePaymentMutation.isPending}
          onClose={() => setShowPaymentModal(false)}
          onSubmit={(payload) => updatePaymentMutation.mutate(payload)}
        />
      )}
    </div>
  );
}

function UpdatePaymentMethodModal({
  initial,
  defaultEmail,
  defaultName,
  isSaving,
  onClose,
  onSubmit,
}: {
  initial?: any;
  defaultEmail: string;
  defaultName: string;
  isSaving: boolean;
  onClose: () => void;
  onSubmit: (payload: any) => void;
}) {
  const [paymentType, setPaymentType] = useState<"card" | "upi">(initial?.type === "upi" ? "upi" : "card");
  const [cardholderName, setCardholderName] = useState(initial?.billingName || defaultName);
  const [billingEmail, setBillingEmail] = useState(initial?.billingEmail || defaultEmail);
  const [cardNumber, setCardNumber] = useState("");
  const [cardExpiry, setCardExpiry] = useState(initial?.expiry || "12/28");
  const [upiId, setUpiId] = useState("");

  const detectBrand = (num: string) => {
    const clean = num.replace(/\D/g, "");
    if (clean.startsWith("4")) return "Visa";
    if (/^5[1-5]/.test(clean)) return "Mastercard";
    if (/^3[47]/.test(clean)) return "Amex";
    return "Card";
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (paymentType === "upi") {
      if (!upiId.includes("@")) return toast.error("Enter a valid UPI ID (e.g. demo@upi)");
      onSubmit({ paymentType: "upi", upiId, cardholderName, billingEmail });
      return;
    }
    const digits = cardNumber.replace(/\D/g, "");
    if (digits.length < 12) return toast.error("Enter a valid card number (at least 12 digits)");
    onSubmit({
      paymentType: "card",
      cardBrand: detectBrand(digits),
      cardLast4: digits.slice(-4),
      cardExpiry,
      cardholderName,
      billingEmail,
    });
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-[2px]" onClick={onClose}>
      <div
        className="w-full max-w-md rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
        style={{ boxShadow: "var(--shadow-5)" }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--hairline)]">
          <h3 className="text-[15px] font-semibold text-[var(--ink)]">Update Payment Method</h3>
          <button type="button" onClick={onClose} className="p-1 rounded text-[var(--mute)] hover:text-[var(--ink)] cursor-pointer">
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-5 space-y-4">
          <div className="grid grid-cols-2 gap-2">
            {(["card", "upi"] as const).map((t) => (
              <button
                key={t}
                type="button"
                onClick={() => setPaymentType(t)}
                className={cn(
                  "h-9 rounded-md text-[13px] font-medium border transition-colors cursor-pointer",
                  paymentType === t
                    ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--link-deep)]"
                    : "border-[var(--hairline)] text-[var(--mute)] hover:text-[var(--ink)]"
                )}
              >
                {t === "card" ? "Credit / Debit Card" : "UPI"}
              </button>
            ))}
          </div>

          <div>
            <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Billing Name</label>
            <input value={cardholderName} onChange={(e) => setCardholderName(e.target.value)} className="form-input" required />
          </div>

          <div>
            <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Billing Email</label>
            <input type="email" value={billingEmail} onChange={(e) => setBillingEmail(e.target.value)} className="form-input" required />
          </div>

          {paymentType === "card" ? (
            <div className="grid grid-cols-3 gap-3">
              <div className="col-span-2">
                <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Card Number</label>
                <input
                  value={cardNumber}
                  onChange={(e) => setCardNumber(e.target.value)}
                  placeholder="4242 4242 4242 4242"
                  className="form-input font-mono"
                  required
                />
              </div>
              <div>
                <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Expiry</label>
                <input
                  value={cardExpiry}
                  onChange={(e) => setCardExpiry(e.target.value)}
                  placeholder="12/28"
                  className="form-input font-mono"
                  required
                />
              </div>
            </div>
          ) : (
            <div>
              <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">UPI ID</label>
              <input
                value={upiId}
                onChange={(e) => setUpiId(e.target.value)}
                placeholder="name@upi"
                className="form-input font-mono"
                required
              />
            </div>
          )}

          <div className="pt-3 border-t border-[var(--hairline)] flex justify-end gap-2">
            <button type="button" onClick={onClose} className="btn-secondary-sm h-9 px-4">
              Cancel
            </button>
            <button type="submit" disabled={isSaving} className="btn-primary-sm h-9 px-4">
              {isSaving ? "Saving..." : "Save Method"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
