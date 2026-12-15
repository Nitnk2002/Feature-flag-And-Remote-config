"use client";
import { useState, useEffect } from "react";
import { motion } from "framer-motion";
import { Key, Plus, Eye, EyeOff, Copy, Trash2, Server, Monitor, X, Check } from "lucide-react";
import { formatRelativeTime, cn } from "@/lib/utils";
import { EnvBadge } from "@/components/shared/Badges";
import { toast } from "sonner";
import type { ApiKey } from "@/types";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch, getAuthUser } from "@/lib/api";

export default function ApiKeysPage() {
  const queryClient = useQueryClient();
  const [isClient, setIsClient] = useState(false);
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);
  const [newKey, setNewKey] = useState<{name: string, key: string} | null>(null);
  
  useEffect(() => {
    setIsClient(true);
  }, []);

  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";

  const { data: keys = [], isLoading } = useQuery<ApiKey[]>({
    queryKey: ["apiKeys", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/api-keys`),
    enabled: !!authUser,
  });

  const revokeMutation = useMutation({
    mutationFn: (id: string) => apiFetch(`/projects/${projectId}/api-keys/${id}`, { method: "DELETE" }),
    onSuccess: (_, variables) => {
      queryClient.invalidateQueries({ queryKey: ["apiKeys", projectId] });
      toast.success("API key revoked");
    },
    onError: (err: any) => toast.error(err.message || "Failed to revoke API key"),
  });

  const createMutation = useMutation({
    mutationFn: (params: { name: string, environment: string, type: string }) => {
      return apiFetch(`/projects/${projectId}/api-keys`, {
        method: "POST",
        body: JSON.stringify(params),
      });
    },
    onSuccess: (data) => {
      queryClient.invalidateQueries({ queryKey: ["apiKeys", projectId] });
      setNewKey({ name: data.name, key: data.key });
      toast.success("API key created successfully");
    },
    onError: (err: any) => toast.error(err.message || "Failed to create API key"),
  });

  const [revealed, setRevealed] = useState<Record<string, boolean>>({});

  const maskKey = (key?: string) => (key ? key.slice(0, 10) + "•".repeat(20) : "••••••••••••");

  const handleCopy = async (key?: string) => {
    if (!key) {
      toast.info("Full API key is only shown once at creation time");
      return;
    }
    await navigator.clipboard.writeText(key);
    toast.success("API key copied to clipboard");
  };

  const handleRevoke = (id: string, name: string) => {
    revokeMutation.mutate(id);
  };

  const clientKeys = keys.filter((k) => k.type === "client");
  const serverKeys = keys.filter((k) => k.type === "server");

  if (!isClient) return null;

  return (
    <div className="max-w-4xl mx-auto space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-[var(--text)]">API Keys</h1>
          <p className="text-sm text-[var(--muted)] mt-0.5">Manage SDK keys for your environments</p>
        </div>
        <motion.button
          onClick={() => setIsCreateModalOpen(true)}
          whileHover={{ scale: 1.01 }} whileTap={{ scale: 0.98 }}
          className="btn-primary-sm h-9 px-4"
        >
          <Plus className="w-4 h-4" /> Create Key
        </motion.button>
      </div>

      {/* Warning */}
      <div className="p-4 rounded-xl border border-[rgba(251,191,36,0.25)] bg-[rgba(251,191,36,0.06)] flex items-start gap-3">
        <span className="text-[var(--amber)] text-lg flex-shrink-0">⚠️</span>
        <div>
          <div className="text-sm font-semibold text-[var(--amber)]">Keep server-side keys secret</div>
          <div className="text-xs text-[var(--muted)] mt-0.5">Server-side keys have full read/write access. Never expose them in client-side code or public repositories.</div>
        </div>
      </div>

      {isLoading && <div className="text-sm text-[var(--muted)]">Loading API keys...</div>}

      {/* Client Keys */}
      <KeyGroup
        title="Client-Side Keys"
        subtitle="Safe to use in browser, mobile, and public apps"
        icon={<Monitor className="w-4 h-4 text-[var(--green)]" />}
        keys={clientKeys}
        revealed={revealed}
        onReveal={(id) => setRevealed((p) => ({ ...p, [id]: !p[id] }))}
        onCopy={handleCopy}
        onRevoke={handleRevoke}
        maskKey={maskKey}
      />

      {/* Server Keys */}
      <KeyGroup
        title="Server-Side Keys"
        subtitle="Never expose these in client-side code"
        icon={<Server className="w-4 h-4 text-[var(--red)]" />}
        keys={serverKeys}
        revealed={revealed}
        onReveal={(id) => setRevealed((p) => ({ ...p, [id]: !p[id] }))}
        onCopy={handleCopy}
        onRevoke={handleRevoke}
        maskKey={maskKey}
        danger
      />

      {isCreateModalOpen && (
        <CreateKeyModal
          onClose={() => { setIsCreateModalOpen(false); setNewKey(null); }}
          onSubmit={(data) => createMutation.mutate(data)}
          isLoading={createMutation.isPending}
          newKey={newKey}
        />
      )}
    </div>
  );
}

function CreateKeyModal({ onClose, onSubmit, isLoading, newKey }: {
  onClose: () => void;
  onSubmit: (data: { name: string, environment: string, type: string }) => void;
  isLoading: boolean;
  newKey: { name: string, key: string } | null;
}) {
  const [name, setName] = useState("");
  const [environment, setEnvironment] = useState("development");
  const [type, setType] = useState("client");
  const [copied, setCopied] = useState(false);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name) return toast.error("Key name is required");
    onSubmit({ name, environment, type });
  };

  const handleCopy = async () => {
    if (newKey) {
      await navigator.clipboard.writeText(newKey.key);
      setCopied(true);
      toast.success("API key copied to clipboard");
      setTimeout(() => setCopied(false), 2000);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-sm">
      <motion.div
        initial={{ opacity: 0, scale: 0.95, y: 20 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        className="w-full max-w-md bg-[var(--bg2)] border border-[var(--border)] rounded-xl shadow-2xl overflow-hidden"
      >
        <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--border)]">
          <h2 className="text-lg font-semibold text-[var(--text)]">
            {newKey ? "API Key Created" : "Create API Key"}
          </h2>
          <button onClick={onClose} className="p-1 rounded-lg text-[var(--muted)] hover:bg-[var(--border2)] hover:text-[var(--text)] transition-colors">
            <X className="w-5 h-5" />
          </button>
        </div>

        {newKey ? (
          <div className="p-5 space-y-6">
            <div className="p-4 rounded-xl border border-[rgba(34,211,165,0.2)] bg-[rgba(34,211,165,0.05)] text-center">
              <div className="w-12 h-12 rounded-full bg-[rgba(34,211,165,0.1)] flex items-center justify-center mx-auto mb-3">
                <Check className="w-6 h-6 text-[var(--green)]" />
              </div>
              <h3 className="text-[var(--text)] font-medium mb-1">Key Ready to Use</h3>
              <p className="text-sm text-[var(--muted)]">Please copy this key now. For security reasons, you will not be able to see it again.</p>
            </div>
            
            <div>
              <label className="block text-sm font-medium text-[var(--text)] mb-2">{newKey.name}</label>
              <div className="flex items-center gap-2">
                <code className="flex-1 px-4 py-3 bg-[var(--card)] border border-[var(--border)] rounded-lg text-sm text-[var(--accent2)] font-mono break-all">
                  {newKey.key}
                </code>
              </div>
            </div>

            <div className="pt-4 flex justify-end gap-3 border-t border-[var(--border)]">
              <button
                onClick={handleCopy}
                className="btn-primary-sm h-9 px-4"
              >
                {copied ? <Check className="w-4 h-4" /> : <Copy className="w-4 h-4" />}
                {copied ? "Copied!" : "Copy Key"}
              </button>
              <button
                onClick={onClose}
                className="btn-secondary-sm h-9 px-4"
              >
                Done
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="p-5 space-y-5">
            <div>
              <label className="block text-sm font-medium text-[var(--text)] mb-1.5">Key Name</label>
              <input
                value={name} onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Next.js Frontend"
                className="form-input"
              />
            </div>

            <div>
              <label className="block text-sm font-medium text-[var(--text)] mb-1.5">Environment</label>
              <select
                value={environment} onChange={(e) => setEnvironment(e.target.value)}
                className="form-input"
              >
                <option value="development">Development</option>
                <option value="staging">Staging</option>
                <option value="production">Production</option>
              </select>
            </div>

            <div>
              <label className="block text-sm font-medium text-[var(--text)] mb-1.5">Key Type</label>
              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  onClick={() => setType("client")}
                  className={`flex flex-col items-center p-3 rounded-lg border text-sm transition-colors cursor-pointer ${
                    type === "client" 
                      ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--text)]" 
                      : "bg-[var(--card)] border-[var(--border)] text-[var(--muted)] hover:border-[var(--hairline-strong)]"
                  }`}
                >
                  <Monitor className="w-5 h-5 mb-2" />
                  <span className="font-medium">Client-Side</span>
                  <span className="text-[10px] text-center mt-1 opacity-70">Safe for browsers & mobile</span>
                </button>
                <button
                  type="button"
                  onClick={() => setType("server")}
                  className={`flex flex-col items-center p-3 rounded-lg border text-sm transition-colors cursor-pointer ${
                    type === "server" 
                      ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--text)]" 
                      : "bg-[var(--card)] border-[var(--border)] text-[var(--muted)] hover:border-[var(--hairline-strong)]"
                  }`}
                >
                  <Server className="w-5 h-5 mb-2" />
                  <span className="font-medium">Server-Side</span>
                  <span className="text-[10px] text-center mt-1 opacity-70">Backend services only</span>
                </button>
              </div>
            </div>

            <div className="pt-4 flex justify-end gap-3 border-t border-[var(--border)]">
              <button
                type="button" onClick={onClose}
                className="btn-secondary-sm h-9 px-4"
              >
                Cancel
              </button>
              <button
                type="submit" disabled={isLoading}
                className="btn-primary-sm h-9 px-4"
              >
                {isLoading ? "Creating..." : "Generate Key"}
              </button>
            </div>
          </form>
        )}
      </motion.div>
    </div>
  );
}

function KeyGroup({
  title, subtitle, icon, keys, revealed, onReveal, onCopy, onRevoke, maskKey, danger = false,
}: {
  title: string; subtitle: string; icon: React.ReactNode;
  keys: ApiKey[]; revealed: Record<string, boolean>;
  onReveal: (id: string) => void; onCopy: (key: string) => void;
  onRevoke: (id: string, name: string) => void; maskKey: (key: string) => string;
  danger?: boolean;
}) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }}
      className="rounded-xl border border-[var(--border)] bg-[var(--card)] overflow-hidden"
    >
      <div className="flex items-center gap-3 px-5 py-4 border-b border-[var(--border)]">
        {icon}
        <div>
          <div className="text-sm font-semibold text-[var(--text)]">{title}</div>
          <div className="text-xs text-[var(--muted)]">{subtitle}</div>
        </div>
      </div>

      {keys.length === 0 ? (
        <div className="py-10 text-center text-sm text-[var(--muted)]">No keys yet</div>
      ) : (
        <div className="divide-y divide-[var(--hairline)]">
          {keys.map((key, i) => (
            <motion.div
              key={key.id}
              initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: i * 0.06 }}
              className="flex items-center gap-4 px-5 py-4 hover:bg-[var(--border)] transition-colors group"
            >
              <div className="flex-1 min-w-0">
                <div className="flex items-center gap-2 mb-1">
                  <span className="text-sm font-medium text-[var(--text)]">{key.name}</span>
                  <EnvBadge env={key.environment} size="sm" />
                </div>
                <code className={cn(
                  "text-xs font-mono break-all",
                  revealed[key.id] ? "text-[var(--accent2)]" : "text-[var(--muted)]"
                )}>
                  {revealed[key.id] ? (key.key || (key as any).keyPreview || maskKey(key.key)) : ((key as any).keyPreview || maskKey(key.key))}
                </code>
                <div className="text-[10px] text-[var(--muted)] mt-1">
                  Created by {key.createdBy || "System"} · {key.lastUsed ? `Last used ${formatRelativeTime(new Date(key.lastUsed))}` : "Never used"}
                </div>
              </div>

              <div className="flex items-center gap-1 flex-shrink-0">
                <button
                  onClick={() => onReveal(key.id)}
                  className="p-2 rounded-lg text-[var(--muted)] hover:bg-[var(--border2)] hover:text-[var(--text)] transition-colors"
                  title={revealed[key.id] ? "Hide key" : "Reveal key"}
                >
                  {revealed[key.id] ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
                <button
                  onClick={() => onCopy(key.key)}
                  className="p-2 rounded-lg text-[var(--muted)] hover:bg-[var(--border2)] hover:text-[var(--text)] transition-colors"
                >
                  <Copy className="w-4 h-4" />
                </button>
                <button
                  onClick={() => onRevoke(key.id, key.name)}
                  className="p-2 rounded-lg text-[var(--muted)] hover:bg-[rgba(248,113,113,0.12)] hover:text-[var(--red)] transition-colors"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            </motion.div>
          ))}
        </div>
      )}
    </motion.div>
  );
}
