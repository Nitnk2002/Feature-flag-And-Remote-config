"use client";
import { useState, useEffect } from "react";
import { useRouter } from "next/navigation";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { useTheme } from "next-themes";
import {
  Settings2,
  Save,
  AlertTriangle,
  Copy,
  Check,
  Sun,
  Moon,
  Monitor,
  Layers,
  X,
} from "lucide-react";
import { toast } from "sonner";
import { apiFetch, getAuthUser } from "@/lib/api";
import { useUIStore } from "@/store/ui-store";
import type { Environment } from "@/types";
import { cn } from "@/lib/utils";

export default function SettingsPage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const { theme, setTheme } = useTheme();
  const { activeEnvironment, setActiveEnvironment } = useUIStore();

  const [isClient, setIsClient] = useState(false);
  const [authUser, setAuthUser] = useState<any>(null);
  const [projectName, setProjectName] = useState("");
  const [description, setDescription] = useState("");
  const [copiedId, setCopiedId] = useState(false);
  const [showDeleteModal, setShowDeleteModal] = useState(false);
  const [confirmSlug, setConfirmSlug] = useState("");

  useEffect(() => {
    setIsClient(true);
    setAuthUser(getAuthUser());
  }, []);

  const projectId = authUser?.projectId || "default";
  const projectSlug = authUser?.projectSlug || "web-app";

  const { data: project, isLoading } = useQuery({
    queryKey: ["projectDetail", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}`),
    enabled: !!authUser?.projectId,
  });

  useEffect(() => {
    if (project) {
      setProjectName(project.name || projectSlug);
      setDescription(project.description || "");
    } else if (authUser) {
      setProjectName(authUser.projectSlug || "Web App");
    }
  }, [project, authUser, projectSlug]);

  const updateMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/projects/${projectId}`, {
        method: "PUT",
        body: JSON.stringify({ name: projectName, description }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["projectDetail", projectId] });
      queryClient.invalidateQueries({ queryKey: ["orgProjects", authUser?.orgId] });
      toast.success("Project settings saved.");
    },
    onError: (err: any) => toast.error(err.message || "Failed to update project settings"),
  });

  const deleteMutation = useMutation({
    mutationFn: () => apiFetch(`/projects/${projectId}`, { method: "DELETE" }),
    onSuccess: () => {
      toast.success("Project deleted.");
      setShowDeleteModal(false);
      router.push("/login");
    },
    onError: (err: any) => toast.error(err.message || "Failed to delete project"),
  });

  const handleCopyProjectId = async () => {
    await navigator.clipboard.writeText(projectId);
    setCopiedId(true);
    toast.success("Project ID copied");
    setTimeout(() => setCopiedId(false), 1800);
  };

  if (!isClient) return null;

  return (
    <div className="max-w-4xl mx-auto space-y-6 pb-12" style={{ fontFamily: "var(--font-sans)" }}>
      <div>
        <h1 className="display-sm text-[var(--ink)]">Project Settings</h1>
        <p className="body-sm text-[var(--mute)] mt-0.5">
          Configure project metadata, workspace appearance, default environment, and danger zone.
        </p>
      </div>

      {/* General Settings */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (!projectName.trim()) return toast.error("Project name is required");
          updateMutation.mutate();
        }}
        className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
        style={{ boxShadow: "var(--shadow-2)" }}
      >
        <div className="px-6 py-4 border-b border-[var(--hairline)] flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Settings2 className="w-4 h-4 text-[var(--mute)]" />
            <h2 className="text-[14px] font-semibold text-[var(--ink)]">General Settings</h2>
          </div>
          {isLoading && <span className="text-xs text-[var(--mute)]">Loading...</span>}
        </div>

        <div className="p-6 space-y-5">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
            <div>
              <label htmlFor="proj-name" className="block text-[13px] font-medium text-[var(--ink)] mb-1.5">
                Project Name
              </label>
              <input
                id="proj-name"
                value={projectName}
                onChange={(e) => setProjectName(e.target.value)}
                placeholder="Web App"
                className="form-input"
                required
              />
            </div>
            <div>
              <label className="block text-[13px] font-medium text-[var(--ink)] mb-1.5">
                Project Slug
              </label>
              <input
                readOnly
                value={project?.slug || projectSlug}
                className="form-input font-mono opacity-75 cursor-not-allowed"
              />
            </div>
          </div>

          <div>
            <label htmlFor="proj-desc" className="block text-[13px] font-medium text-[var(--ink)] mb-1.5">
              Description
            </label>
            <textarea
              id="proj-desc"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              rows={2}
              placeholder="Describe what this project controls..."
              className="w-full px-3 py-2.5 rounded-md bg-[var(--canvas)] border border-[var(--hairline)] text-sm text-[var(--ink)] placeholder:text-[var(--mute)] focus:outline-none focus:border-[var(--link)] transition-colors resize-none"
            />
          </div>

          <div>
            <label className="block text-[13px] font-medium text-[var(--ink)] mb-1.5">
              Project ID
            </label>
            <div className="flex items-center gap-2 max-w-md">
              <input
                readOnly
                value={projectId}
                className="form-input font-mono text-[13px] opacity-80 cursor-not-allowed"
              />
              <button
                type="button"
                onClick={handleCopyProjectId}
                className="btn-secondary-sm h-10 px-3 flex-shrink-0"
                title="Copy Project ID"
              >
                {copiedId ? <Check className="w-4 h-4 text-[var(--success)]" /> : <Copy className="w-4 h-4" />}
              </button>
            </div>
            <p className="text-[12px] text-[var(--mute)] mt-1.5">
              Used in REST API & SDK endpoints. Cannot be modified.
            </p>
          </div>

          <div className="pt-2 border-t border-[var(--hairline)] flex justify-end">
            <button type="submit" disabled={updateMutation.isPending} className="btn-primary-sm h-9 px-4">
              <Save className="w-3.5 h-3.5" />
              {updateMutation.isPending ? "Saving..." : "Save Changes"}
            </button>
          </div>
        </div>
      </form>

      {/* Appearance & Environment Preferences */}
      <div
        className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
        style={{ boxShadow: "var(--shadow-2)" }}
      >
        <div className="px-6 py-4 border-b border-[var(--hairline)] flex items-center gap-2">
          <Layers className="w-4 h-4 text-[var(--mute)]" />
          <h2 className="text-[14px] font-semibold text-[var(--ink)]">Appearance & Workspace Defaults</h2>
        </div>

        <div className="p-6 grid grid-cols-1 md:grid-cols-2 gap-6">
          <div>
            <label className="block text-[13px] font-medium text-[var(--ink)] mb-2">Interface Theme</label>
            <div className="grid grid-cols-3 gap-2">
              {[
                { id: "light", label: "Light", icon: Sun },
                { id: "dark", label: "Dark", icon: Moon },
                { id: "system", label: "System", icon: Monitor },
              ].map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  onClick={() => {
                    setTheme(opt.id);
                    toast.success(`Theme switched to ${opt.label}`);
                  }}
                  className={cn(
                    "flex items-center justify-center gap-1.5 h-10 rounded-md border text-[13px] font-medium transition-colors cursor-pointer",
                    theme === opt.id
                      ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--link-deep)]"
                      : "border-[var(--hairline)] text-[var(--mute)] hover:text-[var(--ink)]"
                  )}
                >
                  <opt.icon className="w-3.5 h-3.5" />
                  {opt.label}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="block text-[13px] font-medium text-[var(--ink)] mb-2">Active Environment</label>
            <div className="grid grid-cols-3 gap-2">
              {(["development", "staging", "production"] as Environment[]).map((env) => (
                <button
                  key={env}
                  type="button"
                  onClick={() => {
                    setActiveEnvironment(env);
                    toast.success(`Active environment set to ${env}`);
                  }}
                  className={cn(
                    "h-10 rounded-md border text-[12.5px] font-medium capitalize transition-colors cursor-pointer",
                    activeEnvironment === env
                      ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--link-deep)]"
                      : "border-[var(--hairline)] text-[var(--mute)] hover:text-[var(--ink)]"
                  )}
                >
                  {env === "development" ? "Dev" : env === "staging" ? "Preview" : "Prod"}
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>

      {/* Danger Zone */}
      <div className="rounded-xl border border-[var(--error-border)] bg-[var(--error-soft)] overflow-hidden">
        <div className="px-6 py-4 border-b border-[var(--error-border)] flex items-center gap-2">
          <AlertTriangle className="w-4 h-4 text-[var(--error)]" />
          <h2 className="text-[14px] font-semibold text-[var(--error-deep)]">Danger Zone</h2>
        </div>
        <div className="p-6 flex items-center justify-between flex-wrap gap-4 bg-[var(--canvas)]">
          <div>
            <h3 className="text-[14px] font-medium text-[var(--ink)]">Delete Project</h3>
            <p className="text-[12.5px] text-[var(--mute)] mt-0.5">
              Permanently delete this project and disconnect its flags, remote configs, and API keys.
            </p>
          </div>
          <button
            type="button"
            onClick={() => {
              setConfirmSlug("");
              setShowDeleteModal(true);
            }}
            className="px-4 h-9 rounded-md bg-[var(--error-soft)] border border-[var(--error-border)] text-[var(--error-deep)] hover:bg-[var(--error)] hover:text-white text-[13px] font-medium transition-colors cursor-pointer"
          >
            Delete Project
          </button>
        </div>
      </div>

      {/* Delete Confirmation Modal */}
      {showDeleteModal && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-[2px]"
          onClick={() => setShowDeleteModal(false)}
        >
          <div
            className="w-full max-w-md rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
            style={{ boxShadow: "var(--shadow-5)" }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--hairline)]">
              <h3 className="text-[15px] font-semibold text-[var(--error-deep)]">Confirm Project Deletion</h3>
              <button
                type="button"
                onClick={() => setShowDeleteModal(false)}
                className="p-1 rounded text-[var(--mute)] hover:text-[var(--ink)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="p-5 space-y-4">
              <p className="text-[13px] text-[var(--body)]">
                This action cannot be undone. Type{" "}
                <code className="font-mono font-semibold text-[var(--ink)]">{project?.slug || projectSlug}</code> to confirm.
              </p>
              <input
                value={confirmSlug}
                onChange={(e) => setConfirmSlug(e.target.value)}
                placeholder={project?.slug || projectSlug}
                className="form-input font-mono"
              />
              <div className="flex justify-end gap-2 pt-2">
                <button type="button" onClick={() => setShowDeleteModal(false)} className="btn-secondary-sm h-9 px-4">
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={confirmSlug !== (project?.slug || projectSlug) || deleteMutation.isPending}
                  onClick={() => deleteMutation.mutate()}
                  className="px-4 h-9 rounded-md bg-[var(--error)] text-white text-[13px] font-medium disabled:opacity-40 cursor-pointer"
                >
                  {deleteMutation.isPending ? "Deleting..." : "Permanently Delete"}
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
