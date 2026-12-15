"use client";
import { useState, useEffect } from "react";
import { motion } from "framer-motion";
import { Search, Filter, X, Download } from "lucide-react";
import { EnvBadge } from "@/components/shared/Badges";
import { formatRelativeTime, cn } from "@/lib/utils";
import type { AuditAction } from "@/types";
import { useQuery } from "@tanstack/react-query";
import { apiFetch, getAuthUser } from "@/lib/api";
import { toast } from "sonner";

const actionConfig: Record<AuditAction, { label: string; color: string; bg: string }> = {
  flag_created: { label: "Created", color: "text-[var(--green)]", bg: "bg-[rgba(34,211,165,0.1)]" },
  flag_updated: { label: "Updated", color: "text-[var(--blue)]", bg: "bg-[rgba(96,165,250,0.1)]" },
  flag_enabled: { label: "Enabled", color: "text-[var(--green)]", bg: "bg-[rgba(34,211,165,0.1)]" },
  flag_disabled: { label: "Disabled", color: "text-[var(--red)]", bg: "bg-[rgba(248,113,113,0.1)]" },
  flag_deleted: { label: "Deleted", color: "text-[var(--red)]", bg: "bg-[rgba(248,113,113,0.1)]" },
  flag_archived: { label: "Archived", color: "text-[var(--mute)]", bg: "bg-[var(--canvas-soft-2)]" },
  config_created: { label: "Created", color: "text-[var(--green)]", bg: "bg-[rgba(34,211,165,0.1)]" },
  config_updated: { label: "Updated", color: "text-[var(--blue)]", bg: "bg-[rgba(96,165,250,0.1)]" },
  config_deleted: { label: "Deleted", color: "text-[var(--red)]", bg: "bg-[rgba(248,113,113,0.1)]" },
  api_key_created: { label: "Key Created", color: "text-[var(--amber)]", bg: "bg-[rgba(251,191,36,0.1)]" },
  api_key_revoked: { label: "Key Revoked", color: "text-[var(--red)]", bg: "bg-[rgba(248,113,113,0.1)]" },
  member_invited: { label: "Invited", color: "text-[var(--cyan)]", bg: "bg-[rgba(34,211,238,0.1)]" },
  member_removed: { label: "Removed", color: "text-[var(--red)]", bg: "bg-[rgba(248,113,113,0.1)]" },
};

const targetTypeIcon: Record<string, string> = {
  flag: "🏴",
  config: "⚙️",
  api_key: "🔑",
  member: "👤",
};

export default function AuditLogsPage() {
  const [search, setSearch] = useState("");
  const [filterAction, setFilterAction] = useState<string>("all");
  const [isClient, setIsClient] = useState(false);

  useEffect(() => {
    setIsClient(true);
  }, []);

  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";

  const { data: auditLogs = [], isLoading } = useQuery({
    queryKey: ["auditLogs", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/audit-logs`),
    enabled: !!authUser,
    refetchInterval: 5000,
  });

  const filtered = auditLogs.filter((log: any) => {
    const matchesSearch =
      !search.trim() ||
      (log.actorName || "").toLowerCase().includes(search.toLowerCase()) ||
      (log.targetName || "").toLowerCase().includes(search.toLowerCase()) ||
      (log.action || "").toLowerCase().includes(search.toLowerCase());
    const matchesAction =
      filterAction === "all" ||
      (log.action || "").toLowerCase().includes(filterAction);
    return matchesSearch && matchesAction;
  });

  const handleExportCsv = () => {
    if (filtered.length === 0) {
      toast.info("No audit logs to export");
      return;
    }
    const header = ["Timestamp", "Actor", "Action", "Target", "Environment"];
    const rows: string[][] = filtered.map((l: any) => [
      l.timestamp || l.createdAt || "",
      l.actorName || "",
      l.action || "",
      l.targetName || "",
      l.environment || "",
    ]);
    const csv = [header, ...rows]
      .map((r) => r.map((v) => `"${String(v).replace(/"/g, '""')}"`).join(","))
      .join("\n");
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `flagflow-audit-logs.csv`;
    a.click();
    URL.revokeObjectURL(url);
    toast.success(`Exported ${filtered.length} audit log entries`);
  };

  if (!isClient) return null;

  return (
    <div className="max-w-5xl mx-auto space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-[var(--text)]">Audit Logs</h1>
          <p className="text-sm text-[var(--muted)] mt-0.5">Track all changes made to flags, configs, and settings</p>
        </div>
        <button onClick={handleExportCsv} className="btn-secondary-sm h-9 px-3">
          <Download className="w-3.5 h-3.5" strokeWidth={1.5} /> Export CSV
        </button>
      </div>

      <div className="flex items-center gap-3 flex-wrap sm:flex-nowrap">
        <div className="flex-1 relative min-w-[220px]">
          <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-[var(--muted)]" strokeWidth={1.5} />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search logs by actor, flag, or action..."
            className="form-input pl-9 pr-9"
          />
          {search && (
            <button
              type="button"
              onClick={() => setSearch("")}
              aria-label="Clear search"
              className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 rounded text-[var(--muted)] hover:text-[var(--ink)] hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
            >
              <X className="w-3.5 h-3.5" strokeWidth={1.75} />
            </button>
          )}
        </div>
        <div className="relative flex items-center">
          <Filter className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-[var(--muted)]" strokeWidth={1.5} />
          <select
            value={filterAction}
            onChange={(e) => setFilterAction(e.target.value)}
            aria-label="Filter logs by action"
            className="form-input pl-8 pr-8 w-auto min-w-[140px] cursor-pointer"
          >
            <option value="all">All actions</option>
            <option value="created">Created</option>
            <option value="updated">Updated</option>
            <option value="enabled">Enabled</option>
            <option value="disabled">Disabled</option>
            <option value="deleted">Deleted</option>
            <option value="api_key">API Keys</option>
          </select>
        </div>
      </div>

      {/* Timeline */}
      <div className="relative space-y-0">
        <div className="absolute left-[28px] top-4 bottom-4 w-px bg-[var(--border2)]" />
        
        {isLoading && <div className="text-sm text-[var(--muted)] text-center pt-8">Loading logs...</div>}
        
        {filtered.map((log: any, i: number) => {
          const cfg = actionConfig[log.action as AuditAction] || { label: log.action, color: "text-[var(--muted)]", bg: "bg-[var(--border2)]" };
          return (
            <motion.div
              key={log.id}
              initial={{ opacity: 0, x: -10 }}
              animate={{ opacity: 1, x: 0 }}
              transition={{ delay: i * 0.06 }}
              className="flex gap-4 py-3 group"
            >
              {/* Timeline dot */}
              <div className="flex-shrink-0 w-14 flex justify-center pt-1">
                <div className={cn("w-6 h-6 rounded-full flex items-center justify-center text-[11px] z-10", cfg.bg)}>
                  {targetTypeIcon[log.targetType] ?? "📋"}
                </div>
              </div>

              {/* Content */}
              <div className="flex-1 rounded-xl border border-[var(--border)] bg-[var(--card)] px-4 py-3 hover:border-[var(--border2)] transition-colors">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-2 flex-wrap">
                      {/* Actor */}
                      <div className="flex items-center gap-1.5">
                        <div className="w-5 h-5 rounded-full bg-gradient-to-br from-[var(--accent)] to-[var(--accent2)] flex items-center justify-center text-white text-[9px] font-bold">
                          {log.actorName?.[0] ?? "U"}
                        </div>
                        <span className="text-sm font-medium text-[var(--text)]">{log.actorName}</span>
                      </div>
                      {/* Action */}
                      <span className={cn("px-2 py-0.5 rounded-full text-[11px] font-semibold", cfg.bg, cfg.color)}>
                        {cfg.label}
                      </span>
                      {/* Target */}
                      <span className="text-sm text-[var(--muted)]">
                        <code className="text-[var(--accent2)] font-mono">{log.targetName}</code>
                      </span>
                      {/* Env */}
                      {log.environment && <EnvBadge env={log.environment} size="sm" />}
                    </div>

                    {/* Changes */}
                    {log.changes && log.changes.length > 0 && (
                      <div className="mt-2 flex flex-wrap gap-2">
                        {log.changes.map((change: any, j: number) => (
                          <div key={j} className="flex items-center gap-1.5 px-2 py-1 rounded-md bg-[rgba(255,255,255,0.04)] border border-[var(--border)] text-xs">
                            <span className="text-[var(--muted)]">{change.field}:</span>
                            <code className="text-[var(--red)]">{change.from}</code>
                            <span className="text-[var(--muted)]">→</span>
                            <code className="text-[var(--green)]">{change.to}</code>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>

                  <div className="text-xs text-[var(--muted)] whitespace-nowrap flex-shrink-0">
                    {formatRelativeTime(new Date(log.timestamp || log.createdAt))}
                  </div>
                </div>
              </div>
            </motion.div>
          );
        })}
      </div>
    </div>
  );
}
