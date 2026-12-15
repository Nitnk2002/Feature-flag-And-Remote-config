"use client";
import { useState, useEffect } from "react";
import { AnimatePresence, motion } from "framer-motion";
import Link from "next/link";
import { Search, Plus, MoreHorizontal, Copy, Edit, Archive, Trash2, Flag, X } from "lucide-react";
import { FlagToggle } from "@/components/flags/FlagToggle";
import { StatusBadge } from "@/components/shared/Badges";
import { EmptyState } from "@/components/shared/EmptyState";
import { formatRelativeTime, cn } from "@/lib/utils";
import { toast } from "sonner";
import type { Environment, FlagType } from "@/types";
import { useUIStore } from "@/store/ui-store";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch, getAuthUser } from "@/lib/api";

const typeColors: Record<FlagType, string> = {
  boolean: "bg-[var(--link-bg-soft)] text-[var(--link-deep)] border-[var(--link-border)]",
  string: "bg-[var(--canvas-soft-2)] text-[var(--body)] border-[var(--hairline)]",
  number: "bg-[var(--warning-soft)] text-[var(--warning-deep)] border-[var(--warning-border)]",
  json: "bg-[var(--cyan-soft)] text-[var(--cyan)] border-[var(--cyan-border)]",
};

export default function FlagsPage() {
  const { activeEnvironment } = useUIStore();
  const [search, setSearch] = useState("");
  const [openMenu, setOpenMenu] = useState<string | null>(null);
  const [isClient, setIsClient] = useState(false);

  useEffect(() => { setIsClient(true); }, []);

  const queryClient = useQueryClient();
  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";
  const base = `/app/${authUser?.orgSlug || "acme"}/${authUser?.projectSlug || "web-app"}`;

  const { data: flags = [], isLoading: loading } = useQuery({
    queryKey: ["flags", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/flags`),
    enabled: !!authUser,
  });

  const toggleMutation = useMutation({
    mutationFn: async (params: { flag: any, env: string, enabled: boolean }) => {
      const updatedEnv = params.flag.environments.map((e: any) =>
        e.environment === params.env ? { ...e, enabled: params.enabled } : e
      );
      return apiFetch(`/projects/${projectId}/flags/${params.flag.key}`, {
        method: "PUT",
        body: JSON.stringify({ ...params.flag, environments: updatedEnv })
      });
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["flags", projectId] }),
  });

  const deleteMutation = useMutation({
    mutationFn: async (key: string) => apiFetch(`/projects/${projectId}/flags/${key}`, { method: "DELETE" }),
    onSuccess: (_, key) => {
      toast.success(`Flag '${key}' deleted`);
      queryClient.invalidateQueries({ queryKey: ["flags", projectId] });
    }
  });

  const filtered = flags.filter((f: any) =>
    f.key.includes(search.toLowerCase()) ||
    f.name?.toLowerCase().includes(search.toLowerCase()) ||
    f.description?.toLowerCase().includes(search.toLowerCase())
  );

  const handleToggle = (flag: any) => {
    const envConfig = flag.environments?.find((e: any) => e.environment === activeEnvironment);
    const newVal = !(envConfig?.enabled ?? false);
    toggleMutation.mutate({ flag, env: activeEnvironment, enabled: newVal }, {
      onSuccess: () => toast.success(`Flag '${flag.key}' ${newVal ? "enabled" : "disabled"} in ${activeEnvironment}`)
    });
  };

  if (!isClient) return null;

  return (
    <div className="max-w-6xl mx-auto space-y-4" style={{ fontFamily: "var(--font-sans)" }}>
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="display-sm" style={{ color: "var(--ink)" }}>Feature Flags</h1>
          <p className="body-sm mt-0.5 capitalize" style={{ color: "var(--mute)" }}>
            {filtered.length} flag{filtered.length !== 1 ? "s" : ""} · {activeEnvironment}
          </p>
        </div>
        <Link href={`${base}/flags/new`}>
          <button className="btn-primary-sm">
            <Plus className="w-3.5 h-3.5" strokeWidth={2} /> Create Flag
          </button>
        </Link>
      </div>

      {/* Search */}
      <div className="relative max-w-[400px]">
        <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 w-3.5 h-3.5" strokeWidth={1.5} style={{ color: "var(--mute)" }} />
        <input
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Search flags by key or description..."
          className="form-input pl-9 pr-9"
        />
        {search && (
          <button
            type="button"
            onClick={() => setSearch("")}
            aria-label="Clear search"
            className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 rounded text-[var(--mute)] hover:text-[var(--ink)] hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
          >
            <X className="w-3.5 h-3.5" strokeWidth={1.75} />
          </button>
        )}
      </div>

      {/* Table */}
      <div className="rounded-lg overflow-hidden" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-2)" }}>
        {/* Table Header */}
        <div
          className="grid grid-cols-[2fr_1fr_1fr_100px_80px_120px_40px] gap-4 px-5 py-2.5"
          style={{ background: "var(--canvas-soft)", borderBottom: "1px solid var(--hairline)" }}
        >
          {["Flag Key", "Type", "Rollout", "Status", "Toggle", "Updated", ""].map((h) => (
            <div key={h} className="caption-mono" style={{ color: "var(--mute)" }}>{h}</div>
          ))}
        </div>

        {/* Rows */}
        {loading ? (
          Array.from({ length: 5 }).map((_, i) => (
            <div key={i} className="grid grid-cols-[2fr_1fr_1fr_100px_80px_120px_40px] gap-4 px-5 py-3.5 animate-pulse" style={{ borderBottom: "1px solid var(--hairline)" }}>
              <div className="h-4 rounded" style={{ background: "var(--canvas-soft-2)" }} />
              <div className="h-4 rounded w-12" style={{ background: "var(--canvas-soft-2)" }} />
              <div className="h-4 rounded" style={{ background: "var(--canvas-soft-2)" }} />
              <div className="h-4 rounded w-16" style={{ background: "var(--canvas-soft-2)" }} />
              <div className="h-4 rounded w-8" style={{ background: "var(--canvas-soft-2)" }} />
              <div className="h-4 rounded w-16" style={{ background: "var(--canvas-soft-2)" }} />
              <div className="h-4 rounded w-4" style={{ background: "var(--canvas-soft-2)" }} />
            </div>
          ))
        ) : filtered.length === 0 ? (
          <EmptyState
            icon={<Flag className="w-5 h-5" strokeWidth={1.5} />}
            title="No feature flags yet."
            description="Create your first feature flag to start controlling features in your application."
            action={
              <Link href={`${base}/flags/new`}>
                <button className="btn-primary-sm"><Plus className="w-3.5 h-3.5" strokeWidth={2} /> Create Flag</button>
              </Link>
            }
            className="m-4"
          />
        ) : (
          <AnimatePresence>
            {filtered.map((flag: any, i: number) => {
              const envConfig = flag.environments?.find((e: any) => e.environment === activeEnvironment as Environment);
              return (
                <motion.div
                  key={flag.id}
                  initial={{ opacity: 0 }}
                  animate={{ opacity: 1 }}
                  transition={{ delay: i * 0.03 }}
                  className="grid grid-cols-[2fr_1fr_1fr_100px_80px_120px_40px] gap-4 px-5 py-3.5 items-center relative transition-colors"
                  style={{ borderBottom: i < filtered.length - 1 ? "1px solid var(--hairline)" : "none" }}
                  onMouseEnter={e => (e.currentTarget as HTMLDivElement).style.background = "var(--canvas-soft)"}
                  onMouseLeave={e => (e.currentTarget as HTMLDivElement).style.background = "transparent"}
                >
                  {/* Key */}
                  <div className="min-w-0">
                    <Link href={`${base}/flags/${flag.key}`}>
                      <div className="text-[13px] font-medium truncate cursor-pointer" style={{ color: "var(--ink)", fontFamily: "var(--font-mono)" }}
                        onMouseEnter={e => (e.currentTarget as HTMLDivElement).style.color = "var(--link)"}
                        onMouseLeave={e => (e.currentTarget as HTMLDivElement).style.color = "var(--ink)"}
                      >
                        {flag.key}
                      </div>
                    </Link>
                    <div className="text-[11px] mt-0.5 truncate" style={{ color: "var(--mute)" }}>{flag.description}</div>
                  </div>

                  {/* Type */}
                  <div>
                    <span className={cn("px-2 py-0.5 rounded text-[11px] font-medium border", typeColors[flag.type as FlagType] || typeColors.boolean)}>
                      {flag.type}
                    </span>
                  </div>

                  {/* Rollout */}
                  <div className="flex items-center gap-2">
                    <div className="flex-1 h-1 rounded-full overflow-hidden" style={{ background: "var(--hairline)" }}>
                      <div
                        className="h-full rounded-full"
                        style={{ width: `${envConfig?.rolloutPercentage ?? 0}%`, background: "var(--ink)" }}
                      />
                    </div>
                    <span className="text-[11px] w-8 text-right" style={{ color: "var(--mute)" }}>{envConfig?.rolloutPercentage ?? 0}%</span>
                  </div>

                  {/* Status */}
                  <StatusBadge status={envConfig?.enabled ? "enabled" : "disabled"} />

                  {/* Toggle */}
                  <div>
                    <FlagToggle
                      enabled={envConfig?.enabled ?? false}
                      environment={activeEnvironment as Environment}
                      size="sm"
                      loading={toggleMutation.isPending && toggleMutation.variables?.flag.id === flag.id}
                      onToggle={() => handleToggle(flag)}
                    />
                  </div>

                  {/* Updated */}
                  <div className="text-[11px]" style={{ color: "var(--mute)" }}>{formatRelativeTime(flag.updatedAt)}</div>

                  {/* Actions */}
                  <div className="relative">
                    <button
                      onClick={() => setOpenMenu(openMenu === flag.id ? null : flag.id)}
                      className="p-1 rounded transition-colors"
                      style={{ color: "var(--mute)" }}
                      onMouseEnter={e => { (e.currentTarget as HTMLButtonElement).style.background = "var(--canvas-soft-2)"; (e.currentTarget as HTMLButtonElement).style.color = "var(--ink)"; }}
                      onMouseLeave={e => { (e.currentTarget as HTMLButtonElement).style.background = "transparent"; (e.currentTarget as HTMLButtonElement).style.color = "var(--mute)"; }}
                    >
                      <MoreHorizontal className="w-4 h-4" strokeWidth={1.5} />
                    </button>
                    {openMenu === flag.id && (
                      <div
                        className="absolute right-0 top-7 w-40 rounded-lg overflow-hidden z-50"
                        style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-5)" }}
                      >
                        {[
                          { label: "Edit", icon: Edit, action: () => {} },
                          { label: "Duplicate", icon: Copy, action: () => {} },
                          { label: "Archive", icon: Archive, action: () => {} },
                          { label: "Delete", icon: Trash2, danger: true, action: () => {
                            if (confirm("Delete this flag?")) deleteMutation.mutate(flag.key);
                          }},
                        ].map((item) => (
                          <button
                            key={item.label}
                            onClick={() => { item.action(); setOpenMenu(null); }}
                            className="w-full flex items-center gap-2.5 px-3 py-2 text-[13px] text-left transition-colors"
                            style={{ color: item.danger ? "var(--error)" : "var(--ink)" }}
                            onMouseEnter={e => (e.currentTarget as HTMLButtonElement).style.background = "var(--canvas-soft)"}
                            onMouseLeave={e => (e.currentTarget as HTMLButtonElement).style.background = "transparent"}
                          >
                            <item.icon className="w-3.5 h-3.5" strokeWidth={1.5} />
                            {item.label}
                          </button>
                        ))}
                      </div>
                    )}
                  </div>
                </motion.div>
              );
            })}
          </AnimatePresence>
        )}

        {/* Footer */}
        {filtered.length > 0 && (
          <div className="flex items-center justify-between px-5 py-3" style={{ borderTop: "1px solid var(--hairline)", background: "var(--canvas-soft)" }}>
            <span className="text-[11px]" style={{ color: "var(--mute)" }}>Showing {filtered.length} of {flags.length} flags</span>
          </div>
        )}
      </div>
    </div>
  );
}
