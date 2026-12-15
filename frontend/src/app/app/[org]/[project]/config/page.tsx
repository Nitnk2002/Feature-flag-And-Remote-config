"use client";
import { useState, useEffect } from "react";
import { motion } from "framer-motion";
import { Search, Plus, Filter, Settings2, Copy, Edit, Trash2, X } from "lucide-react";
import { EmptyState, SkeletonRow } from "@/components/shared/EmptyState";
import { formatRelativeTime, cn, truncate } from "@/lib/utils";
import { toast } from "sonner";
import { useUIStore } from "@/store/ui-store";
import type { ConfigValueType, Environment } from "@/types";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch, getAuthUser } from "@/lib/api";

const typeColors: Record<ConfigValueType, string> = {
  string: "bg-[var(--canvas-soft-2)] text-[var(--body)] border-[var(--hairline)]",
  boolean: "bg-[var(--link-bg-soft)] text-[var(--link-deep)] border-[var(--link-border)]",
  number: "bg-[var(--warning-soft)] text-[var(--warning-deep)] border-[var(--warning-border)]",
  json: "bg-[var(--cyan-soft)] text-[var(--cyan)] border-[var(--cyan-border)]",
};

export default function ConfigPage() {
  const { activeEnvironment } = useUIStore();
  const [search, setSearch] = useState("");
  const [typeFilter, setTypeFilter] = useState<string>("all");
  const [editingValue, setEditingValue] = useState<string | null>(null);
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);
  const [isClient, setIsClient] = useState(false);

  useEffect(() => { setIsClient(true); }, []);
  
  const queryClient = useQueryClient();
  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";

  const { data: configs = [], isLoading } = useQuery({
    queryKey: ["configs", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/remote-configs`),
    enabled: !!authUser,
  });

  const [values, setValues] = useState<Record<string, string>>({});

  const updateMutation = useMutation({
    mutationFn: async (params: { cfg: any, newValue: string }) => {
      let parsedValue: any = params.newValue;
      if (params.cfg.valueType === "json") {
        try { parsedValue = JSON.parse(params.newValue); } catch (e) { throw new Error("Invalid JSON"); }
      } else if (params.cfg.valueType === "number") {
        parsedValue = Number(params.newValue);
      } else if (params.cfg.valueType === "boolean") {
        parsedValue = params.newValue === "true";
      }

      const updatedEnv = params.cfg.environments.map((e: any) => 
        e.environment === activeEnvironment ? { ...e, value: parsedValue } : e
      );

      return apiFetch(`/projects/${projectId}/remote-configs/${params.cfg.key}`, {
        method: "PUT",
        body: JSON.stringify({ ...params.cfg, environments: updatedEnv })
      });
    },
    onSuccess: (data) => {
      queryClient.invalidateQueries({ queryKey: ["configs", projectId] });
      setEditingValue(null);
      toast.success(`Config '${data.key}' updated`);
    },
    onError: (err: any) => toast.error(err.message || "Failed to update config")
  });

  const deleteMutation = useMutation({
    mutationFn: async (key: string) => apiFetch(`/projects/${projectId}/remote-configs/${key}`, { method: "DELETE" }),
    onSuccess: (_, key) => {
      toast.success(`Config '${key}' deleted`);
      queryClient.invalidateQueries({ queryKey: ["configs", projectId] });
    }
  });

  const createMutation = useMutation({
    mutationFn: async (params: { key: string, description: string, valueType: string, initialValue: string }) => {
      let parsedValue: any = params.initialValue;
      if (params.valueType === "json") {
        try { parsedValue = JSON.parse(params.initialValue); } catch (e) { throw new Error("Invalid JSON"); }
      } else if (params.valueType === "number") {
        parsedValue = Number(params.initialValue);
      } else if (params.valueType === "boolean") {
        parsedValue = params.initialValue === "true";
      }

      const environments = ["development", "staging", "production"].map(env => ({
        environment: env,
        value: parsedValue
      }));

      return apiFetch(`/projects/${projectId}/remote-configs`, {
        method: "POST",
        body: JSON.stringify({
          key: params.key,
          description: params.description,
          valueType: params.valueType,
          environments
        })
      });
    },
    onSuccess: (data) => {
      queryClient.invalidateQueries({ queryKey: ["configs", projectId] });
      setIsCreateModalOpen(false);
      toast.success(`Config '${data.key}' created`);
    },
    onError: (err: any) => toast.error(err.message || "Failed to create config")
  });

  const filtered = configs.filter((c: any) => {
    const matchesSearch =
      !search.trim() ||
      c.key.toLowerCase().includes(search.toLowerCase()) ||
      c.description?.toLowerCase().includes(search.toLowerCase());
    const matchesType = typeFilter === "all" || c.valueType === typeFilter;
    return matchesSearch && matchesType;
  });

  const handleExportJson = () => {
    const payload: Record<string, any> = {};
    filtered.forEach((cfg: any) => {
      const envVal = cfg.environments?.find((e: any) => e.environment === activeEnvironment)?.value;
      payload[cfg.key] = envVal;
    });
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `flagflow-config-${activeEnvironment}.json`;
    a.click();
    URL.revokeObjectURL(url);
    toast.success(`Exported ${filtered.length} config key(s) for ${activeEnvironment}`);
  };

  if (!isClient) return null;

  return (
    <div className="max-w-6xl mx-auto space-y-4" style={{ fontFamily: "var(--font-sans)" }}>
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="display-sm" style={{ color: "var(--ink)" }}>Remote Config</h1>
          <p className="body-sm mt-0.5 capitalize" style={{ color: "var(--mute)" }}>
            {filtered.length} keys · {activeEnvironment}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button onClick={handleExportJson} className="btn-secondary-sm">
            Export JSON
          </button>
          <button
            onClick={() => setIsCreateModalOpen(true)}
            className="btn-primary-sm"
          >
            <Plus className="w-3.5 h-3.5" strokeWidth={2} /> Create Config
          </button>
        </div>
      </div>

      {/* Search */}
      <div className="flex items-center gap-2 flex-wrap sm:flex-nowrap">
        <div className="relative flex-1 max-w-[400px]">
          <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 w-3.5 h-3.5" strokeWidth={1.5} style={{ color: "var(--mute)" }} />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search config keys..."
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
        <div className="relative flex items-center">
          <Filter className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 w-3.5 h-3.5" strokeWidth={1.5} style={{ color: "var(--mute)" }} />
          <select
            value={typeFilter}
            onChange={(e) => setTypeFilter(e.target.value)}
            aria-label="Filter config by type"
            className="form-input pl-8 pr-8 w-auto min-w-[130px] cursor-pointer"
          >
            <option value="all">All types</option>
            <option value="string">String</option>
            <option value="number">Number</option>
            <option value="boolean">Boolean</option>
            <option value="json">JSON</option>
          </select>
        </div>
      </div>

      {/* Table */}
      <div className="rounded-lg overflow-hidden" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-2)" }}>
        <div
          className="grid grid-cols-[2fr_1fr_3fr_120px_80px] gap-4 px-5 py-2.5"
          style={{ background: "var(--canvas-soft)", borderBottom: "1px solid var(--hairline)" }}
        >
          {["Key", "Type", "Value", "Updated", ""].map((h) => (
            <div key={h} className="caption-mono" style={{ color: "var(--mute)" }}>{h}</div>
          ))}
        </div>

        {isLoading ? (
          Array.from({ length: 3 }).map((_, i) => <SkeletonRow key={i} />)
        ) : filtered.length === 0 ? (
          <EmptyState
            icon={<Settings2 className="w-5 h-5" strokeWidth={1.5} />}
            title="No config keys yet."
            description="Create your first remote config key to manage application settings dynamically."
            action={
              <button onClick={() => setIsCreateModalOpen(true)} className="btn-primary-sm">
                <Plus className="w-3.5 h-3.5" strokeWidth={2} /> Create Config
              </button>
            }
            className="m-4"
          />
        ) : (
          <div>
            {filtered.map((cfg: any, i: number) => {
              const envVal = cfg.environments?.find((e: any) => e.environment === activeEnvironment)?.value;
              const displayVal = typeof envVal === "object" ? JSON.stringify(envVal) : String(envVal ?? "");
              return (
                <motion.div
                  key={cfg.id}
                  initial={{ opacity: 0 }}
                  animate={{ opacity: 1 }}
                  transition={{ delay: i * 0.03 }}
                  className="grid grid-cols-[2fr_1fr_3fr_120px_80px] gap-4 px-5 py-3.5 items-center transition-colors group"
                  style={{ borderBottom: i < filtered.length - 1 ? "1px solid var(--hairline)" : "none" }}
                  onMouseEnter={e => (e.currentTarget as HTMLDivElement).style.background = "var(--canvas-soft)"}
                  onMouseLeave={e => (e.currentTarget as HTMLDivElement).style.background = "transparent"}
                >
                  <div className="min-w-0">
                    <div className="text-[13px] font-medium truncate" style={{ color: "var(--ink)", fontFamily: "var(--font-mono)" }}>
                      {cfg.key}
                    </div>
                    <div className="text-[11px] mt-0.5 truncate" style={{ color: "var(--mute)" }}>{cfg.description}</div>
                  </div>

                  <div>
                    <span className={cn("px-2 py-0.5 rounded text-[11px] font-medium border", typeColors[cfg.valueType as ConfigValueType] || typeColors.string)}>
                      {cfg.valueType}
                    </span>
                  </div>

                  <div className="min-w-0">
                    {editingValue === cfg.id ? (
                      <div className="flex items-center gap-2">
                        <input
                          value={values[cfg.id] ?? displayVal}
                          onChange={(e) => setValues((prev) => ({ ...prev, [cfg.id]: e.target.value }))}
                          className="flex-1 form-input-sm"
                          style={{ fontFamily: "var(--font-mono)" }}
                          autoFocus
                          disabled={updateMutation.isPending}
                        />
                        <button
                          onClick={() => updateMutation.mutate({ cfg, newValue: values[cfg.id] ?? displayVal })}
                          disabled={updateMutation.isPending}
                          className="btn-primary-sm"
                        >Save</button>
                        <button onClick={() => setEditingValue(null)} className="btn-secondary-sm">Cancel</button>
                      </div>
                    ) : (
                      <code className="text-[12px] font-mono truncate block" style={{ color: "var(--body)" }}>
                        {truncate(displayVal, 60)}
                      </code>
                    )}
                  </div>

                  <div className="text-[11px]" style={{ color: "var(--mute)" }}>{formatRelativeTime(new Date(cfg.updatedAt))}</div>

                  <div className="flex items-center justify-end gap-1">
                    <button onClick={() => { setEditingValue(cfg.id); setValues(prev => ({...prev, [cfg.id]: displayVal})); }} className="p-1 rounded transition-colors text-[var(--mute)] hover:bg-[var(--canvas-soft-2)] hover:text-[var(--ink)]">
                      <Edit className="w-4 h-4" strokeWidth={1.5} />
                    </button>
                    <button onClick={() => { navigator.clipboard.writeText(displayVal); toast.success("Value copied"); }} className="p-1 rounded transition-colors text-[var(--mute)] hover:bg-[var(--canvas-soft-2)] hover:text-[var(--ink)]">
                      <Copy className="w-4 h-4" strokeWidth={1.5} />
                    </button>
                    <button onClick={() => { if (confirm("Delete this config?")) deleteMutation.mutate(cfg.key); }} className="p-1 rounded transition-colors text-[var(--mute)] hover:bg-[var(--error-soft)] hover:text-[var(--error)]">
                      <Trash2 className="w-4 h-4" strokeWidth={1.5} />
                    </button>
                  </div>
                </motion.div>
              );
            })}
          </div>
        )}
      </div>

      {isCreateModalOpen && (
        <CreateConfigModal
          onClose={() => setIsCreateModalOpen(false)}
          onSubmit={(data) => createMutation.mutate(data)}
          isLoading={createMutation.isPending}
        />
      )}
    </div>
  );
}

function CreateConfigModal({ onClose, onSubmit, isLoading }: {
  onClose: () => void;
  onSubmit: (data: { key: string, description: string, valueType: string, initialValue: string }) => void;
  isLoading: boolean;
}) {
  const [key, setKey] = useState("");
  const [description, setDescription] = useState("");
  const [valueType, setValueType] = useState("string");
  const [initialValue, setInitialValue] = useState("");

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!key) return toast.error("Key is required");
    onSubmit({ key, description, valueType, initialValue });
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-[rgba(0,0,0,0.4)] backdrop-blur-sm">
      <motion.div
        initial={{ opacity: 0, scale: 0.95, y: 16 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        className="w-full max-w-md rounded-xl overflow-hidden"
        style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-5)" }}
      >
        <div className="flex items-center justify-between px-5 py-4" style={{ borderBottom: "1px solid var(--hairline)" }}>
          <h2 className="text-[14px] font-semibold" style={{ color: "var(--ink)" }}>Create Remote Config</h2>
          <button onClick={onClose} className="p-1 rounded text-[var(--mute)] hover:bg-[var(--canvas-soft-2)] hover:text-[var(--ink)] transition-colors">
            <X className="w-4 h-4" strokeWidth={1.5} />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-5 space-y-4">
          <div>
            <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>Config Key</label>
            <input
              value={key} onChange={(e) => setKey(e.target.value)}
              placeholder="e.g. max_retries"
              className="form-input" style={{ fontFamily: "var(--font-mono)" }}
            />
          </div>

          <div>
            <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>Description</label>
            <input
              value={description} onChange={(e) => setDescription(e.target.value)}
              placeholder="What is this config for?"
              className="form-input"
            />
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>Value Type</label>
              <select
                value={valueType} onChange={(e) => setValueType(e.target.value)}
                className="form-input"
              >
                <option value="string">String</option>
                <option value="number">Number</option>
                <option value="boolean">Boolean</option>
                <option value="json">JSON</option>
              </select>
            </div>
            <div>
              <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>Initial Value</label>
              {valueType === "boolean" ? (
                <select
                  value={initialValue} onChange={(e) => setInitialValue(e.target.value)}
                  className="form-input"
                >
                  <option value="true">true</option>
                  <option value="false">false</option>
                </select>
              ) : (
                <input
                  value={initialValue} onChange={(e) => setInitialValue(e.target.value)}
                  placeholder={valueType === "json" ? "{}" : "Value"}
                  className="form-input" style={{ fontFamily: "var(--font-mono)" }}
                />
              )}
            </div>
          </div>

          <div className="pt-5 flex justify-end gap-2" style={{ borderTop: "1px solid var(--hairline)" }}>
            <button type="button" onClick={onClose} className="btn-secondary-sm h-9">
              Cancel
            </button>
            <button type="submit" disabled={isLoading} className="btn-primary-sm h-9 px-4">
              {isLoading ? "Creating..." : "Create"}
            </button>
          </div>
        </form>
      </motion.div>
    </div>
  );
}
