import { jsPDF } from "jspdf";

export interface AnalyticsPdfInput {
  orgSlug: string;
  projectSlug: string;
  environment: string;
  totalEvaluations: number;
  uniqueUsers: number;
  avgLatency: string;
  activeFlags: number;
  timeSeries: { date: string; evaluations: number }[];
  topFlags: { key: string; evaluations: number; enabled: boolean; rollout: number }[];
}

function fmtCompact(num: number) {
  if (num >= 1_000_000) return `${(num / 1_000_000).toFixed(1)}M`;
  if (num >= 1_000) return `${(num / 1_000).toFixed(1)}K`;
  return String(num);
}

export function downloadAnalyticsPdf(data: AnalyticsPdfInput) {
  const doc = new jsPDF({ orientation: "portrait", unit: "mm", format: "a4" });
  const pageW = doc.internal.pageSize.getWidth(); // 210mm
  const margin = 16;
  const contentW = pageW - margin * 2;

  // ── 1. FlagFlow Dark Header Band ──
  doc.setFillColor(17, 19, 24);
  doc.rect(0, 0, pageW, 38, "F");
  doc.setFillColor(0, 112, 243);
  doc.rect(0, 0, pageW, 2.2, "F");

  // Logo Mark
  doc.setFillColor(243, 244, 246);
  doc.roundedRect(margin, 10, 9.5, 9.5, 1.6, 1.6, "F");
  doc.setFillColor(17, 19, 24);
  doc.triangle(margin + 4.75, 12.1, margin + 7.6, 17.3, margin + 1.9, 17.3, "F");

  doc.setFont("helvetica", "bold");
  doc.setFontSize(15.5);
  doc.setTextColor(248, 250, 252);
  doc.text("FlagFlow", margin + 12.5, 16.5);

  doc.setFont("helvetica", "normal");
  doc.setFontSize(8.5);
  doc.setTextColor(156, 163, 175);
  doc.text(`${data.orgSlug} / ${data.projectSlug} · Last 30 Days`, margin + 12.5, 22);

  // Right title + Env badge
  doc.setFont("helvetica", "bold");
  doc.setFontSize(14);
  doc.setTextColor(255, 255, 255);
  doc.text("ANALYTICS REPORT", pageW - margin, 15.5, { align: "right" });

  doc.setFont("courier", "normal");
  doc.setFontSize(8.5);
  doc.setTextColor(147, 197, 253);
  doc.text(
    `ENV: ${data.environment.toUpperCase()}  ·  ${new Date().toLocaleDateString("en-US", {
      month: "short",
      day: "numeric",
      year: "numeric",
    })}`,
    pageW - margin,
    22,
    { align: "right" }
  );

  // ── 2. KPI Summary Cards ──
  let y = 45;
  const kpis = [
    { label: "TOTAL EVALUATIONS", value: fmtCompact(data.totalEvaluations) },
    { label: "UNIQUE USERS", value: fmtCompact(data.uniqueUsers) },
    { label: "AVG LATENCY", value: data.avgLatency },
    { label: "ACTIVE FLAGS", value: String(data.activeFlags) },
  ];
  const cardGap = 4;
  const cardW = (contentW - cardGap * 3) / 4;

  kpis.forEach((kpi, idx) => {
    const x = margin + idx * (cardW + cardGap);
    doc.setFillColor(250, 250, 250);
    doc.setDrawColor(229, 231, 235);
    doc.roundedRect(x, y, cardW, 18, 2, 2, "FD");

    doc.setFont("helvetica", "bold");
    doc.setFontSize(6.8);
    doc.setTextColor(107, 114, 128);
    doc.text(kpi.label, x + 3.5, y + 6);

    doc.setFont("courier", "bold");
    doc.setFontSize(13);
    doc.setTextColor(23, 23, 23);
    doc.text(kpi.value, x + 3.5, y + 14);
  });

  // ── 3. Vector Line / Area Chart: Evaluations Over Time ──
  y += 24;
  const chartBoxH = 62;
  doc.setFillColor(255, 255, 255);
  doc.setDrawColor(229, 231, 235);
  doc.roundedRect(margin, y, contentW, chartBoxH, 2, 2, "FD");

  doc.setFont("helvetica", "bold");
  doc.setFontSize(9.5);
  doc.setTextColor(23, 23, 23);
  doc.text("Evaluations Over Time (Last 30 Days)", margin + 4, y + 7);

  const plotX = margin + 14;
  const plotY = y + 12;
  const plotW = contentW - 20;
  const plotH = 38;

  const series = data.timeSeries.length > 0 ? data.timeSeries : [{ date: new Date().toISOString(), evaluations: 0 }];
  const maxVal = Math.max(1, ...series.map((s) => s.evaluations));

  // Horizontal grid lines & Y axis labels
  for (let g = 0; g <= 4; g++) {
    const gy = plotY + (plotH * g) / 4;
    doc.setDrawColor(238, 240, 244);
    doc.setLineWidth(0.2);
    doc.line(plotX, gy, plotX + plotW, gy);

    const tickVal = Math.round(maxVal * (1 - g / 4));
    doc.setFont("courier", "normal");
    doc.setFontSize(7);
    doc.setTextColor(107, 114, 128);
    doc.text(fmtCompact(tickVal), plotX - 2, gy + 1.2, { align: "right" });
  }

  // Plot line segments & subtle vertical area bars
  const stepX = series.length > 1 ? plotW / (series.length - 1) : plotW;
  const points = series.map((pt, i) => ({
    x: plotX + i * stepX,
    y: plotY + plotH - (pt.evaluations / maxVal) * plotH,
    date: pt.date,
  }));

  // Light blue area shading under curve using thin vertical bars
  doc.setDrawColor(219, 234, 254);
  doc.setLineWidth(Math.max(0.8, stepX * 0.55));
  points.forEach((pt) => {
    if (pt.y < plotY + plotH) {
      doc.line(pt.x, pt.y + 0.4, pt.x, plotY + plotH);
    }
  });

  // Main blue trend line (#0070f3)
  doc.setDrawColor(0, 112, 243);
  doc.setLineWidth(0.75);
  for (let i = 0; i < points.length - 1; i++) {
    doc.line(points[i].x, points[i].y, points[i + 1].x, points[i + 1].y);
  }

  // Highlight last point dot
  const lastPt = points[points.length - 1];
  doc.setFillColor(0, 112, 243);
  doc.circle(lastPt.x, lastPt.y, 1.3, "F");

  // X-axis date labels (5 evenly spaced)
  doc.setFont("courier", "normal");
  doc.setFontSize(7);
  doc.setTextColor(107, 114, 128);
  const labelIndices = [0, Math.floor(series.length * 0.25), Math.floor(series.length * 0.5), Math.floor(series.length * 0.75), series.length - 1];
  const seenIdx = new Set<number>();
  labelIndices.forEach((idx) => {
    if (seenIdx.has(idx) || !points[idx]) return;
    seenIdx.add(idx);
    const label = new Date(points[idx].date).toLocaleDateString("en-US", { month: "short", day: "numeric" });
    doc.text(label, points[idx].x, plotY + plotH + 5.5, { align: "center" });
  });

  // ── 4. Vector Bar Chart: Top Flags by Evaluations ──
  y += chartBoxH + 6;
  const barBoxH = 56;
  doc.setFillColor(255, 255, 255);
  doc.setDrawColor(229, 231, 235);
  doc.setLineWidth(0.2);
  doc.roundedRect(margin, y, contentW, barBoxH, 2, 2, "FD");

  doc.setFont("helvetica", "bold");
  doc.setFontSize(9.5);
  doc.setTextColor(23, 23, 23);
  doc.text("Top Flags by Evaluations", margin + 4, y + 7);

  const top5 = data.topFlags.slice(0, 5);
  if (top5.length === 0) {
    doc.setFont("helvetica", "normal");
    doc.setFontSize(9);
    doc.setTextColor(107, 114, 128);
    doc.text("No feature flags found in this environment.", margin + contentW / 2, y + 32, { align: "center" });
  } else {
    const bPlotX = margin + 14;
    const bPlotY = y + 14;
    const bPlotW = contentW - 22;
    const bPlotH = 30;
    const maxBar = Math.max(1, ...top5.map((f) => f.evaluations));

    // Baseline
    doc.setDrawColor(229, 231, 235);
    doc.line(bPlotX, bPlotY + bPlotH, bPlotX + bPlotW, bPlotY + bPlotH);

    const slotW = bPlotW / top5.length;
    const barW = Math.min(20, slotW * 0.52);

    top5.forEach((flag, idx) => {
      const bx = bPlotX + idx * slotW + (slotW - barW) / 2;
      const bh = Math.max(1.5, (flag.evaluations / maxBar) * bPlotH);
      const by = bPlotY + bPlotH - bh;

      doc.setFillColor(0, 112, 243);
      doc.roundedRect(bx, by, barW, bh, 1, 1, "F");

      // Value above bar
      doc.setFont("courier", "bold");
      doc.setFontSize(7.5);
      doc.setTextColor(23, 23, 23);
      doc.text(fmtCompact(flag.evaluations), bx + barW / 2, by - 1.8, { align: "center" });

      // Flag key below bar
      doc.setFont("courier", "normal");
      doc.setFontSize(7);
      doc.setTextColor(75, 85, 99);
      const shortKey = flag.key.length > 14 ? `${flag.key.slice(0, 13)}…` : flag.key;
      doc.text(shortKey, bx + barW / 2, bPlotY + bPlotH + 5, { align: "center" });
    });
  }

  // ── 5. Flag Performance Breakdown Table ──
  y += barBoxH + 6;
  doc.setFillColor(243, 244, 246);
  doc.setDrawColor(229, 231, 235);
  doc.rect(margin, y, contentW, 8, "FD");

  doc.setFont("helvetica", "bold");
  doc.setFontSize(7.2);
  doc.setTextColor(75, 85, 99);
  doc.text("FLAG KEY", margin + 3.5, y + 5.3);
  doc.text("STATUS", margin + 88, y + 5.3);
  doc.text("EVALUATIONS", margin + 122, y + 5.3);
  doc.text("ROLLOUT", pageW - margin - 3.5, y + 5.3, { align: "right" });

  y += 8;
  const rows = data.topFlags.slice(0, 10);
  if (rows.length === 0) {
    doc.setFillColor(255, 255, 255);
    doc.rect(margin, y, contentW, 10, "FD");
    doc.setFont("helvetica", "normal");
    doc.setFontSize(8.5);
    doc.setTextColor(107, 114, 128);
    doc.text("No flags available to display.", margin + 4, y + 6.5);
  } else {
    rows.forEach((flag) => {
      if (y > 270) return;
      doc.setFillColor(255, 255, 255);
      doc.setDrawColor(229, 231, 235);
      doc.rect(margin, y, contentW, 8.5, "FD");

      doc.setFont("courier", "normal");
      doc.setFontSize(8.2);
      doc.setTextColor(23, 23, 23);
      doc.text(flag.key.slice(0, 38), margin + 3.5, y + 5.6);

      doc.setFont("helvetica", "bold");
      doc.setFontSize(7.5);
      if (flag.enabled) {
        doc.setTextColor(15, 157, 88);
        doc.text("ENABLED", margin + 88, y + 5.6);
      } else {
        doc.setTextColor(107, 114, 128);
        doc.text("DISABLED", margin + 88, y + 5.6);
      }

      doc.setFont("courier", "normal");
      doc.setFontSize(8.2);
      doc.setTextColor(23, 23, 23);
      doc.text(flag.evaluations.toLocaleString(), margin + 122, y + 5.6);
      doc.text(`${flag.rollout}%`, pageW - margin - 3.5, y + 5.6, { align: "right" });
      y += 8.5;
    });
  }

  // ── 6. Footer ──
  const footerY = 286;
  doc.setDrawColor(229, 231, 235);
  doc.line(margin, footerY - 4.5, pageW - margin, footerY - 4.5);
  doc.setFont("helvetica", "normal");
  doc.setFontSize(7.8);
  doc.setTextColor(156, 163, 175);
  doc.text("FlagFlow — Feature Flag & Remote Config Analytics Report", margin, footerY);
  doc.text(`Environment: ${data.environment} · Page 1 of 1`, pageW - margin, footerY, { align: "right" });

  doc.save(`flagflow-analytics-${data.environment}.pdf`);
}
