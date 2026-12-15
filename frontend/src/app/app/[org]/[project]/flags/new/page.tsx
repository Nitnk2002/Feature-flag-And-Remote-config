"use client";
import { useState } from "react";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowLeft, Flag } from "lucide-react";
import { toast } from "sonner";
import { slugify } from "@/lib/utils";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch, getAuthUser } from "@/lib/api";

export default function NewFlagPage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";
  const flagsHref = `/app/${authUser?.orgSlug || "acme"}/${authUser?.projectSlug || "web-app"}/flags`;

  const [name, setName] = useState("");
  const [key, setKey] = useState("");
  const [desc, setDesc] = useState("");
  const [type, setType] = useState("boolean");

  const createMutation = useMutation({
    mutationFn: async () => {
      // Create initial environment configs (OFF by default)
      const environments = ["development", "staging", "production"].map((env) => ({
        environment: env,
        enabled: false,
        rolloutPercentage: 100,
        rules: []
      }));
      
      const newFlag = {
        name,
        key,
        description: desc,
        type,
        environments,
        tags: []
      };

      return apiFetch(`/projects/${projectId}/flags`, {
        method: "POST",
        body: JSON.stringify(newFlag)
      });
    },
    onSuccess: (data) => {
      queryClient.invalidateQueries({ queryKey: ["flags", projectId] });
      toast.success(`Flag '${data.key}' created successfully!`);
      router.push(flagsHref);
    },
    onError: (err: any) => {
      toast.error(err.message || "Failed to create flag");
    }
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    createMutation.mutate();
  };

  return (
    <div className="max-w-xl mx-auto space-y-6">
      <div>
        <Link href={flagsHref} className="inline-flex items-center gap-1.5 text-sm text-[var(--muted)] hover:text-[var(--text)] mb-3 transition-colors">
          <ArrowLeft className="w-3.5 h-3.5" /> Feature Flags
        </Link>
        <h1 className="text-xl font-bold text-[var(--text)]">Create Feature Flag</h1>
        <p className="text-sm text-[var(--muted)] mt-0.5">New flags are created in OFF state across all environments.</p>
      </div>

      <form onSubmit={handleSubmit} className="rounded-xl border border-[var(--border)] bg-[var(--card)] p-6 space-y-5">
        <div>
          <label className="block text-xs font-medium text-[var(--muted)] mb-1.5">Flag Name</label>
          <input
            value={name}
            onChange={(e) => { setName(e.target.value); setKey(slugify(e.target.value)); }}
            placeholder="New Checkout Flow"
            className="form-input"
            required
          />
        </div>

        <div>
          <label className="block text-xs font-medium text-[var(--muted)] mb-1.5">Flag Key <span className="text-[10px] text-[var(--link)]">auto-generated</span></label>
          <input
            value={key}
            onChange={(e) => setKey(e.target.value)}
            placeholder="new-checkout-flow"
            className="form-input font-mono"
            required
          />
          <p className="text-[11px] text-[var(--muted)] mt-1">This is the key used in your SDK: <code className="text-[var(--link)]">client.isEnabled(&#39;{key || "flag-key"}&#39;, user)</code></p>
        </div>

        <div>
          <label className="block text-xs font-medium text-[var(--muted)] mb-1.5">Description</label>
          <textarea
            value={desc}
            onChange={(e) => setDesc(e.target.value)}
            placeholder="Describe what this flag controls..."
            rows={3}
            className="w-full px-3 py-2.5 rounded-md bg-[var(--canvas)] border border-[var(--hairline)] text-sm text-[var(--ink)] placeholder:text-[var(--mute)] focus:outline-none focus:border-[var(--link)] transition-colors resize-none"
          />
        </div>

        <div>
          <label className="block text-xs font-medium text-[var(--muted)] mb-2">Flag Type</label>
          <div className="grid grid-cols-4 gap-2">
            {["boolean", "string", "number", "json"].map((t) => (
              <button
                key={t}
                type="button"
                onClick={() => setType(t)}
                className={`py-2 rounded-md text-xs font-medium border transition-colors cursor-pointer ${type === t
                  ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--link-deep)]"
                  : "border-[var(--hairline)] text-[var(--mute)] hover:text-[var(--ink)]"}`}
              >
                {t}
              </button>
            ))}
          </div>
        </div>

        <div className="flex items-center gap-3 pt-2">
          <motion.button
            type="submit"
            disabled={createMutation.isPending || !name || !key}
            whileHover={{ scale: 1.01 }} whileTap={{ scale: 0.98 }}
            className="btn-primary flex-1"
          >
            {createMutation.isPending ? (
              <div className="w-4 h-4 border-2 border-current/30 border-t-current rounded-full animate-spin" />
            ) : (
              <><Flag className="w-4 h-4" /> Create Flag</>
            )}
          </motion.button>
          <Link href={flagsHref}>
            <button type="button" className="btn-secondary">
              Cancel
            </button>
          </Link>
        </div>
      </form>
    </div>
  );
}
