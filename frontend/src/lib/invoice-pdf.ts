import { jsPDF } from "jspdf";

export interface InvoicePdfInput {
  invoiceNumber?: string;
  plan?: string;
  billingCycle?: string;
  subtotalCents?: number;
  discountCents?: number;
  taxCents?: number;
  amountCents?: number;
  currency?: string;
  status?: string;
  paymentMethodSummary?: string;
  billingName?: string;
  billingCompany?: string;
  billingEmail?: string;
  billingAddress?: string;
  billingCity?: string;
  billingState?: string;
  billingPostalCode?: string;
  billingCountry?: string;
  taxId?: string;
  orgName?: string;
  createdAt?: string | Date;
  periodStart?: string | Date;
  periodEnd?: string | Date;
}

function fmtMoney(cents: number, currency = "USD") {
  const val = (cents / 100).toFixed(2);
  return currency === "USD" ? `$${val}` : `${val} ${currency}`;
}

function fmtDate(d?: string | Date) {
  if (!d) return "—";
  const date = typeof d === "string" ? new Date(d) : d;
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleDateString("en-US", {
    year: "numeric",
    month: "short",
    day: "numeric",
  });
}

function planDetails(plan?: string) {
  const key = (plan || "hobby").toLowerCase();
  if (key === "enterprise") {
    return {
      title: "FlagFlow Enterprise Plan",
      quota: "10,000,000 flag evaluations / mo · Unlimited projects · 2-year audit logs · 99.99% SLA",
    };
  }
  if (key === "pro") {
    return {
      title: "FlagFlow Pro Plan",
      quota: "1,000,000 flag evaluations / mo · Attribute targeting · 90-day audit logs · Key rotation",
    };
  }
  return {
    title: "FlagFlow Hobby Plan",
    quota: "10,000 flag evaluations / mo · 3 environments · 7-day audit logs",
  };
}

export function downloadFlagFlowInvoicePdf(inv: InvoicePdfInput) {
  const doc = new jsPDF({ orientation: "portrait", unit: "mm", format: "a4" });
  const pageW = doc.internal.pageSize.getWidth(); // 210mm
  const margin = 18;
  const contentW = pageW - margin * 2;

  const invoiceNo = inv.invoiceNumber || `INV-${new Date().getFullYear()}-000001`;
  const currency = inv.currency || "USD";
  const status = (inv.status || "PAID").toUpperCase();
  const amountCents = inv.amountCents ?? 0;
  const subtotalCents = inv.subtotalCents && inv.subtotalCents > 0 ? inv.subtotalCents : amountCents;
  const discountCents = inv.discountCents ?? Math.max(0, subtotalCents - amountCents);
  const taxCents = inv.taxCents ?? 0;
  const cycle = (inv.billingCycle || "monthly").toLowerCase();
  const planMeta = planDetails(inv.plan);

  // ── 1. Top Dark Header Band (matches FlagFlow --code-bg #111318) ──
  doc.setFillColor(17, 19, 24);
  doc.rect(0, 0, pageW, 42, "F");

  // Developer-blue top accent bar (#0070f3)
  doc.setFillColor(0, 112, 243);
  doc.rect(0, 0, pageW, 2.2, "F");

  // FlagFlow Logo Square + Triangle
  doc.setFillColor(243, 244, 246);
  doc.roundedRect(margin, 12, 10, 10, 1.8, 1.8, "F");
  doc.setFillColor(17, 19, 24);
  doc.triangle(margin + 5, 14.3, margin + 8, 19.7, margin + 2, 19.7, "F");

  // FlagFlow Brand Title
  doc.setFont("helvetica", "bold");
  doc.setFontSize(17);
  doc.setTextColor(248, 250, 252);
  doc.text("FlagFlow", margin + 13.5, 18.8);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(8.5);
  doc.setTextColor(156, 163, 175);
  doc.text("Feature Flag & Remote Config Infrastructure", margin + 13.5, 24);

  // Right side: INVOICE & PAID Pill
  doc.setFont("helvetica", "bold");
  doc.setFontSize(18);
  doc.setTextColor(255, 255, 255);
  doc.text("INVOICE", pageW - margin, 17.5, { align: "right" });

  doc.setFont("courier", "normal");
  doc.setFontSize(9.5);
  doc.setTextColor(147, 197, 253);
  doc.text(invoiceNo, pageW - margin, 23.5, { align: "right" });

  // Status Pill
  const badgeW = 20;
  const badgeX = pageW - margin - badgeW;
  doc.setFillColor(15, 157, 88);
  doc.roundedRect(badgeX, 27, badgeW, 6.2, 1.5, 1.5, "F");
  doc.setFont("helvetica", "bold");
  doc.setFontSize(8);
  doc.setTextColor(255, 255, 255);
  doc.text(status, badgeX + badgeW / 2, 31.3, { align: "center" });

  // ── 2. Metadata Strip ──
  let y = 51;
  doc.setFillColor(250, 250, 250);
  doc.setDrawColor(229, 231, 235);
  doc.roundedRect(margin, y, contentW, 18, 2, 2, "FD");

  const metaCols = [
    { label: "DATE ISSUED", value: fmtDate(inv.createdAt || new Date()) },
    {
      label: "BILLING PERIOD",
      value:
        inv.periodStart && inv.periodEnd
          ? `${fmtDate(inv.periodStart)} – ${fmtDate(inv.periodEnd)}`
          : cycle === "yearly"
            ? "Annual Subscription"
            : "Monthly Subscription",
    },
    { label: "PAYMENT METHOD", value: inv.paymentMethodSummary || "Card" },
    { label: "CURRENCY", value: currency },
  ];

  const colWidths = [34, 62, 54, 24];
  let cx = margin + 4;
  metaCols.forEach((col, i) => {
    doc.setFont("helvetica", "bold");
    doc.setFontSize(7);
    doc.setTextColor(107, 114, 128);
    doc.text(col.label, cx, y + 6.5);

    doc.setFont("helvetica", "normal");
    doc.setFontSize(9);
    doc.setTextColor(23, 23, 23);
    doc.text(col.value, cx, y + 13);
    cx += colWidths[i];
  });

  // ── 3. Bill From & Bill To Columns ──
  y = 78;
  const midX = margin + contentW / 2 + 4;

  // Bill From (Issuer)
  doc.setFont("helvetica", "bold");
  doc.setFontSize(7.5);
  doc.setTextColor(0, 112, 243);
  doc.text("BILL FROM", margin, y);

  doc.setFont("helvetica", "bold");
  doc.setFontSize(11);
  doc.setTextColor(23, 23, 23);
  doc.text("FlagFlow Technologies, Inc.", margin, y + 6.5);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(9);
  doc.setTextColor(75, 85, 99);
  const issuerLines = [
    "548 Market Street, Suite 41200",
    "San Francisco, CA 94104, United States",
    "billing@flagflow.dev",
    "Tax / GST ID: US-FF-94-3829104",
  ];
  issuerLines.forEach((line, idx) => {
    doc.text(line, margin, y + 12.5 + idx * 5);
  });

  // Bill To (Customer)
  doc.setFont("helvetica", "bold");
  doc.setFontSize(7.5);
  doc.setTextColor(0, 112, 243);
  doc.text("BILL TO", midX, y);

  const customerTitle = inv.billingCompany?.trim() || inv.billingName?.trim() || inv.orgName || "FlagFlow Customer";
  doc.setFont("helvetica", "bold");
  doc.setFontSize(11);
  doc.setTextColor(23, 23, 23);
  doc.text(customerTitle, midX, y + 6.5);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(9);
  doc.setTextColor(75, 85, 99);

  const billToLines: string[] = [];
  if (inv.billingCompany?.trim() && inv.billingName?.trim()) {
    billToLines.push(`Attn: ${inv.billingName.trim()}`);
  }
  if (inv.orgName?.trim() && inv.orgName.trim() !== customerTitle) {
    billToLines.push(`Workspace: ${inv.orgName.trim()}`);
  }
  if (inv.billingAddress?.trim()) {
    billToLines.push(inv.billingAddress.trim());
  }
  const cityStateZip = [inv.billingCity, inv.billingState, inv.billingPostalCode]
    .map((s) => s?.trim())
    .filter(Boolean)
    .join(", ");
  if (cityStateZip) {
    billToLines.push(cityStateZip);
  }
  if (inv.billingCountry?.trim()) {
    billToLines.push(inv.billingCountry.trim());
  }
  if (inv.billingEmail?.trim()) {
    billToLines.push(inv.billingEmail.trim());
  }
  if (inv.taxId?.trim()) {
    billToLines.push(`Tax / GST / VAT ID: ${inv.taxId.trim()}`);
  }
  if (billToLines.length === 0) {
    billToLines.push("Address not provided");
  }

  billToLines.forEach((line, idx) => {
    doc.text(line, midX, y + 12.5 + idx * 5);
  });

  // ── 4. Line Items Table ──
  const addressBlockH = Math.max(issuerLines.length, billToLines.length) * 5 + 18;
  y = y + addressBlockH + 6;

  // Table header
  doc.setFillColor(243, 244, 246);
  doc.setDrawColor(229, 231, 235);
  doc.rect(margin, y, contentW, 9, "FD");

  doc.setFont("helvetica", "bold");
  doc.setFontSize(7.5);
  doc.setTextColor(75, 85, 99);
  doc.text("DESCRIPTION", margin + 4, y + 6);
  doc.text("CYCLE", margin + 106, y + 6);
  doc.text("QTY", margin + 132, y + 6);
  doc.text("AMOUNT", pageW - margin - 4, y + 6, { align: "right" });

  // Row 1: Plan Subscription
  y += 9;
  const rowH = 22;
  doc.setFillColor(255, 255, 255);
  doc.setDrawColor(229, 231, 235);
  doc.rect(margin, y, contentW, rowH, "FD");

  doc.setFont("helvetica", "bold");
  doc.setFontSize(10);
  doc.setTextColor(23, 23, 23);
  doc.text(planMeta.title, margin + 4, y + 7.5);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(8);
  doc.setTextColor(107, 114, 128);
  const quotaWrapped = doc.splitTextToSize(planMeta.quota, 96);
  doc.text(quotaWrapped, margin + 4, y + 13);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(9);
  doc.setTextColor(23, 23, 23);
  doc.text(cycle === "yearly" ? "Annual" : "Monthly", margin + 106, y + 8.5);
  doc.text("1", margin + 134, y + 8.5);

  doc.setFont("courier", "bold");
  doc.setFontSize(10);
  doc.text(fmtMoney(subtotalCents, currency), pageW - margin - 4, y + 8.5, { align: "right" });

  // ── 5. Totals Summary Box ──
  y += rowH + 10;
  const sumW = 78;
  const sumX = pageW - margin - sumW;

  doc.setFont("helvetica", "normal");
  doc.setFontSize(9);
  doc.setTextColor(75, 85, 99);
  doc.text("Subtotal", sumX, y);
  doc.setFont("courier", "normal");
  doc.setTextColor(23, 23, 23);
  doc.text(fmtMoney(subtotalCents, currency), pageW - margin, y, { align: "right" });

  if (discountCents > 0) {
    y += 6.5;
    doc.setFont("helvetica", "normal");
    doc.setTextColor(15, 157, 88);
    doc.text("Annual Discount (20%)", sumX, y);
    doc.setFont("courier", "normal");
    doc.text(`-${fmtMoney(discountCents, currency)}`, pageW - margin, y, { align: "right" });
  }

  y += 6.5;
  doc.setFont("helvetica", "normal");
  doc.setTextColor(75, 85, 99);
  doc.text("Tax (0%)", sumX, y);
  doc.setFont("courier", "normal");
  doc.setTextColor(23, 23, 23);
  doc.text(fmtMoney(taxCents, currency), pageW - margin, y, { align: "right" });

  // Hairline divider
  y += 4;
  doc.setDrawColor(0, 112, 243);
  doc.setLineWidth(0.5);
  doc.line(sumX, y, pageW - margin, y);
  doc.setLineWidth(0.2);

  // Total Paid
  y += 7.5;
  doc.setFont("helvetica", "bold");
  doc.setFontSize(11);
  doc.setTextColor(23, 23, 23);
  doc.text("Total Paid", sumX, y);
  doc.setFont("courier", "bold");
  doc.setFontSize(12.5);
  doc.setTextColor(0, 112, 243);
  doc.text(`${fmtMoney(amountCents, currency)} ${currency}`, pageW - margin, y, { align: "right" });

  // ── 6. Payment Confirmation Note Box ──
  y += 16;
  doc.setFillColor(248, 250, 252);
  doc.setDrawColor(229, 231, 235);
  doc.roundedRect(margin, y, contentW, 20, 2, 2, "FD");

  doc.setFont("helvetica", "bold");
  doc.setFontSize(8.5);
  doc.setTextColor(23, 23, 23);
  doc.text("Payment Confirmation & Notes", margin + 4, y + 6.5);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(8);
  doc.setTextColor(75, 85, 99);
  doc.text(
    `Paid in full via ${inv.paymentMethodSummary || "Card"} on ${fmtDate(inv.createdAt || new Date())}. Raw card numbers and CVCs are never stored.`,
    margin + 4,
    y + 12
  );
  doc.text(
    "For billing questions, contact billing@flagflow.dev with your invoice number.",
    margin + 4,
    y + 16.5
  );

  // ── 7. Footer ──
  const footerY = 282;
  doc.setDrawColor(229, 231, 235);
  doc.line(margin, footerY - 5, pageW - margin, footerY - 5);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(8);
  doc.setTextColor(156, 163, 175);
  doc.text("FlagFlow — Ship fearlessly. Control everything.", margin, footerY);
  doc.text(`${invoiceNo} · Page 1 of 1`, pageW - margin, footerY, { align: "right" });

  doc.save(`${invoiceNo}.pdf`);
}
