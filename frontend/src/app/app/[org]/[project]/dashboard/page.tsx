"use client";
import { motion } from "framer-motion";
import Link from "next/link";
import { useState, useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import { BarChart3, TrendingUp, Activity, ArrowRight, Clock, Flag, Plus } from "lucide-react";
import { mockSdkConnections } from "@/lib/mock-data";
import { formatRelativeTime } from "@/lib/utils";
import { apiFetch, getAuthUser } from "@/lib/api";

const sdkLangIcon: Record<string, string> = {
  JavaScript: "JS", Python: "PY", Go: "GO", Java: "JV", "React Native": "RN",
};

export default function DashboardPage() {
  const [isClient, setIsClient] = useState(false);

  useEffect(() => { setIsClient(true); }, []);

  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";
  const base = `/app/${authUser?.orgSlug || "acme"}/${authUser?.projectSlug || "web-app"}`;

  const { data: stats } = useQuery({
    queryKey: ["dashboardStats", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/dashboard/stats`),
    enabled: !!authUser,
  });

  const { data: auditLogs, isLoading: logsLoading } = useQuery({
    queryKey: ["auditLogs", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/audit-logs`),
    enabled: !!authUser,
    refetchInterval: 5000,
  });

  const statsCards = [
    { label: "Total Flags", value: stats?.totalFlags ?? "—", icon: Flag },
    { label: "Active Flags", value: stats?.activeFlags ?? "—", icon: Activity },
    { label: "Evaluations Today", value: stats?.evaluationsToday ?? "—", icon: TrendingUp },
    { label: "Connected SDKs", value: stats?.connectedSdks ?? "—", icon: BarChart3 },
  ];

  if (!isClient) return null;

  const hour = new Date().getHours();
  const greeting = hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening";

  return (
    <div className="max-w-6xl mx-auto space-y-6" style={{ fontFamily: "var(--font-sans)" }}>

      {/* Welcome Banner */}
      <div
        className="rounded-lg px-6 py-5 relative overflow-hidden mesh-gradient"
        style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-2)" }}
      >
        <h1 suppressHydrationWarning className="display-md mb-1" style={{ color: "var(--ink)" }}>
          {greeting}, {authUser?.name || "there"}.
        </h1>
        <p className="body-sm" style={{ color: "var(--body)" }}>
          Here&apos;s what&apos;s happening with your feature flags today.
        </p>
        <div className="mt-4 flex items-center gap-2">
          <Link href={`${base}/flags`}>
            <button className="btn-primary-sm">
              <Plus className="w-3.5 h-3.5" strokeWidth={2} /> New Flag
            </button>
          </Link>
          <Link href={`${base}/analytics`}>
            <button className="btn-secondary-sm">View Analytics</button>
          </Link>
        </div>
      </div>

      {/* Stats Grid */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
        {statsCards.map((card, i) => (
          <motion.div
            key={card.label}
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ delay: i * 0.06 }}
          >
            <div
              className="rounded-lg p-5 transition-all"
              style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-2)" }}
              onMouseEnter={e => (e.currentTarget as HTMLDivElement).style.borderColor = "var(--hairline-strong)"}
              onMouseLeave={e => (e.currentTarget as HTMLDivElement).style.borderColor = "var(--hairline)"}
            >
              <div
                className="w-8 h-8 rounded-lg flex items-center justify-center mb-3"
                style={{ background: "var(--canvas-soft-2)" }}
              >
                <card.icon className="w-4 h-4" strokeWidth={1.5} style={{ color: "var(--ink)" }} />
              </div>
              <div className="display-md" style={{ color: "var(--ink)" }}>{card.value}</div>
              <div className="body-sm mt-0.5" style={{ color: "var(--mute)" }}>{card.label}</div>
            </div>
          </motion.div>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        {/* Recent Activity */}
        <motion.div
          initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.25 }}
          className="lg:col-span-2 rounded-lg overflow-hidden"
          style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-2)" }}
        >
          <div
            className="flex items-center justify-between px-5 py-3.5"
            style={{ borderBottom: "1px solid var(--hairline)" }}
          >
            <div className="flex items-center gap-2">
              <Clock className="w-4 h-4" strokeWidth={1.5} style={{ color: "var(--mute)" }} />
              <span className="text-[13px] font-medium" style={{ color: "var(--ink)" }}>Recent Activity</span>
            </div>
            <Link href={`${base}/audit-logs`} className="flex items-center gap-1 text-[12px]" style={{ color: "var(--link)", textDecoration: "none" }}>
              View all <ArrowRight className="w-3 h-3" strokeWidth={1.5} />
            </Link>
          </div>

          <div style={{ borderBottom: "0" }}>
            {logsLoading ? (
              <div className="px-5 py-8 text-center text-[13px]" style={{ color: "var(--mute)" }}>Loading activity...</div>
            ) : auditLogs && auditLogs.length > 0 ? (
              auditLogs.slice(0, 5).map((log: any, i: number) => (
                <div
                  key={log.id}
                  className="flex gap-3 px-5 py-3.5 transition-colors"
                  style={{
                    borderBottom: i < 4 ? "1px solid var(--hairline)" : "none",
                  }}
                  onMouseEnter={e => (e.currentTarget as HTMLDivElement).style.background = "var(--canvas-soft)"}
                  onMouseLeave={e => (e.currentTarget as HTMLDivElement).style.background = "transparent"}
                >
                  <div
                    className="w-7 h-7 rounded-full flex items-center justify-center flex-shrink-0 text-[11px] font-semibold"
                    style={{ background: "var(--canvas-soft-2)", border: "1px solid var(--hairline)", color: "var(--ink)" }}
                  >
                    {log.actorName ? log.actorName.charAt(0).toUpperCase() : "U"}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-[13px]" style={{ color: "var(--ink)" }}>
                      <span className="font-medium">{log.actorName}</span>{" "}
                      <span style={{ color: "var(--body)" }}>{log.action?.replace(/_/g, " ")}</span>{" "}
                      <span className="font-medium" style={{ fontFamily: "var(--font-mono)", fontSize: 12 }}>{log.targetName}</span>
                    </p>
                    <p className="text-[11px] mt-0.5" style={{ color: "var(--mute)" }}>
                      {formatRelativeTime(new Date(log.timestamp || log.createdAt))}
                    </p>
                  </div>
                </div>
              ))
            ) : (
              <div className="px-5 py-8 text-center text-[13px]" style={{ color: "var(--mute)" }}>No recent activity</div>
            )}
          </div>
        </motion.div>

        {/* SDK Health */}
        <motion.div
          initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.32 }}
          className="rounded-lg overflow-hidden"
          style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-2)" }}
        >
          <div className="flex items-center gap-2 px-5 py-3.5" style={{ borderBottom: "1px solid var(--hairline)" }}>
            <Activity className="w-4 h-4" strokeWidth={1.5} style={{ color: "var(--mute)" }} />
            <span className="text-[13px] font-medium" style={{ color: "var(--ink)" }}>SDK Health</span>
          </div>
          <div>
            {mockSdkConnections.map((sdk, i) => (
              <div
                key={sdk.id}
                className="flex items-center gap-3 px-5 py-3 transition-colors"
                style={{ borderBottom: i < mockSdkConnections.length - 1 ? "1px solid var(--hairline)" : "none" }}
                onMouseEnter={e => (e.currentTarget as HTMLDivElement).style.background = "var(--canvas-soft)"}
                onMouseLeave={e => (e.currentTarget as HTMLDivElement).style.background = "transparent"}
              >
                <div
                  className="w-7 h-7 rounded-[4px] flex items-center justify-center text-[10px] font-mono font-semibold flex-shrink-0"
                  style={{ background: "var(--canvas-soft-2)", border: "1px solid var(--hairline)", color: "var(--ink)" }}
                >
                  {sdkLangIcon[sdk.language] ?? "??"}
                </div>
                <div className="flex-1 min-w-0">
                  <div className="text-[13px] font-medium truncate" style={{ color: "var(--ink)" }}>{sdk.language}</div>
                  <div className="text-[11px]" style={{ color: "var(--mute)" }}>v{sdk.version} · {formatRelativeTime(sdk.lastSeen)}</div>
                </div>
                <div
                  className="w-2 h-2 rounded-full flex-shrink-0"
                  style={{
                    background: sdk.status === "connected" ? "var(--success)"
                      : sdk.status === "stale" ? "var(--warning)"
                      : "var(--hairline-strong)"
                  }}
                />
              </div>
            ))}
          </div>
        </motion.div>
      </div>
    </div>
  );
}
