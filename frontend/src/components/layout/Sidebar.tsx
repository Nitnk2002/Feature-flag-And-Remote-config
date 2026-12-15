"use client";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import {
  LayoutDashboard, Flag, Settings2, BarChart3, Key,
  ClipboardList, Users, ChevronLeft, ChevronsUpDown, LogOut, FileText,
  PlayCircle, CreditCard, Check, Plus, X,
} from "lucide-react";
import { cn, slugify } from "@/lib/utils";
import { useUIStore } from "@/store/ui-store";
import { apiFetch, getAuthUser, setAuthUser as saveAuthUser, logoutAndRevoke } from "@/lib/api";
import { toast } from "sonner";

export function Sidebar() {
  const pathname = usePathname();
  const router = useRouter();
  const queryClient = useQueryClient();
  const { sidebarCollapsed, toggleSidebar } = useUIStore();
  const [authUser, setAuthUser] = useState<any>(null);
  const [projectMenuOpen, setProjectMenuOpen] = useState(false);
  const [showCreateProject, setShowCreateProject] = useState(false);
  const [newProjName, setNewProjName] = useState("");
  const [newProjSlug, setNewProjSlug] = useState("");
  const [newProjDesc, setNewProjDesc] = useState("");

  useEffect(() => {
    setAuthUser(getAuthUser());
  }, []);

  const orgId = authUser?.orgId;
  const { data: projects = [] } = useQuery({
    queryKey: ["orgProjects", orgId],
    queryFn: () => apiFetch(`/projects/org/${orgId}`),
    enabled: !!orgId,
  });

  const createProjectMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/projects/org/${orgId}`, {
        method: "POST",
        body: JSON.stringify({
          name: newProjName.trim(),
          slug: newProjSlug.trim() || slugify(newProjName),
          description: newProjDesc.trim(),
        }),
      }),
    onSuccess: (created: any) => {
      queryClient.invalidateQueries({ queryKey: ["orgProjects", orgId] });
      toast.success(`Project '${created.name}' created!`);
      setShowCreateProject(false);
      setNewProjName("");
      setNewProjSlug("");
      setNewProjDesc("");
      handleSwitchProject(created);
    },
    onError: (err: any) => toast.error(err.message || "Failed to create project"),
  });

  const handleSwitchProject = (proj: any) => {
    if (!authUser) return;
    const updated = {
      ...authUser,
      projectId: proj.id,
      projectSlug: proj.slug,
    };
    saveAuthUser(updated);
    setAuthUser(updated);
    setProjectMenuOpen(false);
    queryClient.invalidateQueries();
    router.push(`/app/${updated.orgSlug || "acme"}/${proj.slug}/dashboard`);
    toast.success(`Switched to project '${proj.slug}'`);
  };

  const isActive = (href: string) => pathname === href || pathname.startsWith(href + "/");

  const orgSlug = authUser?.orgSlug || "acme";
  const projectSlug = authUser?.projectSlug || "web-app";
  const basePath = `/app/${orgSlug}/${projectSlug}`;

  const navItems = [
    { label: "Dashboard", href: `${basePath}/dashboard`, icon: LayoutDashboard },
    { label: "Live Demo", href: `${basePath}/demo`, icon: PlayCircle },
    { label: "Feature Flags", href: `${basePath}/flags`, icon: Flag },
    { label: "Remote Config", href: `${basePath}/config`, icon: Settings2 },
    { label: "Analytics", href: `${basePath}/analytics`, icon: BarChart3 },
    { label: "Audit Logs", href: `${basePath}/audit-logs`, icon: ClipboardList },
    { label: "API Keys", href: `${basePath}/api-keys`, icon: Key },
  ];

  const bottomItems = [
    { label: "Docs", href: `${basePath}/docs`, icon: FileText },
    { label: "Team", href: `${basePath}/settings/team`, icon: Users },
    { label: "Billing", href: `${basePath}/settings/billing`, icon: CreditCard },
    { label: "Settings", href: `${basePath}/settings`, icon: Settings2 },
  ];

  const initials = authUser?.name
    ? authUser.name.split(" ").map((n: string) => n[0]).join("").slice(0, 2).toUpperCase()
    : "U";

  return (
    <>
      <aside
        style={{ width: sidebarCollapsed ? 56 : 240 }}
        className="flex flex-col h-screen fixed top-0 left-0 z-40 bg-[var(--canvas)] border-r border-[var(--hairline)] overflow-visible transition-[width] duration-200 ease-in-out"
      >
        {/* Logo */}
        <div className="flex items-center gap-2.5 px-3.5 h-16 border-b border-[var(--hairline)] flex-shrink-0">
          <div className="w-7 h-7 rounded-[6px] bg-[var(--ink)] flex items-center justify-center flex-shrink-0">
            <svg width="14" height="14" viewBox="0 0 14 14" fill="none" xmlns="http://www.w3.org/2000/svg">
              <path d="M7 1L13 12H1L7 1Z" fill="var(--on-primary)" />
            </svg>
          </div>
          {!sidebarCollapsed && (
            <Link href={`${basePath}/dashboard`} className="font-semibold text-[var(--ink)] text-[15px] tracking-tight hover:opacity-70 transition-opacity">
              FlagFlow
            </Link>
          )}
        </div>

        {/* Project Selector */}
        {!sidebarCollapsed && (
          <div className="px-3 py-2 border-b border-[var(--hairline)] flex-shrink-0 relative">
            <button
              type="button"
              onClick={() => setProjectMenuOpen((prev) => !prev)}
              aria-expanded={projectMenuOpen}
              className="w-full flex items-center gap-2 px-2 py-1.5 rounded-[var(--radius-sm)] hover:bg-[var(--canvas-soft-2)] transition-colors text-left cursor-pointer"
            >
              <div className="w-5 h-5 rounded-[4px] bg-[var(--canvas-soft-2)] border border-[var(--hairline)] flex-shrink-0 flex items-center justify-center">
                <div className="w-2.5 h-2.5 rounded-[2px] bg-[var(--ink)]" />
              </div>
              <div className="flex-1 min-w-0">
                <div className="text-[13px] font-medium text-[var(--ink)] truncate">{projectSlug}</div>
                <div className="text-[11px] text-[var(--mute)] truncate font-mono">{orgSlug}/{projectSlug}</div>
              </div>
              <ChevronsUpDown className="w-3.5 h-3.5 text-[var(--mute)] flex-shrink-0" />
            </button>

            {projectMenuOpen && (
              <div
                className="absolute left-3 right-3 top-full mt-1 rounded-lg border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden z-50"
                style={{ boxShadow: "var(--shadow-5)" }}
              >
                <div className="px-3 py-2 text-[10px] font-mono uppercase tracking-wider text-[var(--mute)] border-b border-[var(--hairline)] bg-[var(--canvas-soft)]">
                  Projects ({projects.length || 1})
                </div>
                <div className="max-h-48 overflow-y-auto py-1">
                  {(projects.length > 0 ? projects : [{ id: authUser?.projectId, slug: projectSlug, name: projectSlug }]).map((proj: any) => {
                    const active = proj.id === authUser?.projectId || proj.slug === projectSlug;
                    return (
                      <button
                        key={proj.id || proj.slug}
                        type="button"
                        onClick={() => handleSwitchProject(proj)}
                        className="w-full flex items-center justify-between gap-2 px-3 py-2 text-left text-[13px] hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
                      >
                        <div className="min-w-0">
                          <div className="font-medium text-[var(--ink)] truncate">{proj.name || proj.slug}</div>
                          <div className="text-[11px] font-mono text-[var(--mute)] truncate">{proj.slug}</div>
                        </div>
                        {active && <Check className="w-3.5 h-3.5 text-[var(--link)] flex-shrink-0" />}
                      </button>
                    );
                  })}
                </div>
                <div className="border-t border-[var(--hairline)] p-1.5 bg-[var(--canvas-soft)]">
                  <button
                    type="button"
                    onClick={() => {
                      setProjectMenuOpen(false);
                      setShowCreateProject(true);
                    }}
                    className="w-full flex items-center gap-2 px-2.5 py-1.5 rounded text-[12.5px] font-medium text-[var(--link)] hover:bg-[var(--link-bg-soft)] transition-colors cursor-pointer"
                  >
                    <Plus className="w-3.5 h-3.5" /> New Project
                  </button>
                </div>
              </div>
            )}
          </div>
        )}

        {/* Main Nav */}
        <nav className="flex-1 px-2 py-2 overflow-y-auto space-y-0.5">
          {navItems.map((item) => {
            const active = isActive(item.href);
            return (
              <Link key={item.href} href={item.href} title={sidebarCollapsed ? item.label : undefined}>
                <div
                  className={cn(
                    "nav-row",
                    active && "active",
                    sidebarCollapsed && "justify-center px-0"
                  )}
                >
                  <item.icon className="w-4 h-4 flex-shrink-0" strokeWidth={1.5} />
                  {!sidebarCollapsed && <span>{item.label}</span>}
                </div>
              </Link>
            );
          })}
        </nav>

        {/* Bottom Nav */}
        <div className="px-2 py-2 border-t border-[var(--hairline)] space-y-0.5 flex-shrink-0">
          {bottomItems.map((item) => (
            <Link key={item.href} href={item.href} title={sidebarCollapsed ? item.label : undefined}>
              <div className={cn("nav-row", isActive(item.href) && "active", sidebarCollapsed && "justify-center px-0")}>
                <item.icon className="w-4 h-4 flex-shrink-0" strokeWidth={1.5} />
                {!sidebarCollapsed && <span>{item.label}</span>}
              </div>
            </Link>
          ))}

          {/* Collapse Toggle */}
          <button
            onClick={toggleSidebar}
            title={sidebarCollapsed ? "Expand sidebar" : "Collapse sidebar"}
            className={cn("nav-row w-full", sidebarCollapsed && "justify-center px-0")}
          >
            <ChevronLeft
              className="w-4 h-4 flex-shrink-0 transition-transform duration-200"
              style={{ transform: sidebarCollapsed ? "rotate(180deg)" : "none" }}
              strokeWidth={1.5}
            />
            {!sidebarCollapsed && <span>Collapse</span>}
          </button>
        </div>

        {/* User */}
        <div className={cn(
          "flex items-center gap-2.5 p-3 border-t border-[var(--hairline)] flex-shrink-0",
          sidebarCollapsed && "justify-center"
        )}>
          <Link href={`${basePath}/profile`} className="w-7 h-7 rounded-full bg-[var(--canvas-soft-2)] border border-[var(--hairline)] flex items-center justify-center flex-shrink-0 text-[var(--ink)] text-[11px] font-semibold no-underline">
            {initials}
          </Link>
          {!sidebarCollapsed && (
            <>
              <Link href={`${basePath}/profile`} className="flex-1 min-w-0 no-underline">
                <div className="text-[13px] font-medium text-[var(--ink)] truncate">{authUser?.name || "User"}</div>
                <div className="text-[11px] text-[var(--mute)] truncate">{authUser?.username || "user@example.com"}</div>
              </Link>
              <button
                onClick={() => logoutAndRevoke()}
                title="Log out"
                className="p-1 rounded text-[var(--mute)] hover:text-[var(--error)] hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
              >
                <LogOut className="w-3.5 h-3.5" strokeWidth={1.5} />
              </button>
            </>
          )}
        </div>
      </aside>

      {/* Create New Project Modal */}
      {showCreateProject && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-[2px]"
          onClick={() => setShowCreateProject(false)}
        >
          <div
            className="w-full max-w-md rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
            style={{ boxShadow: "var(--shadow-5)" }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--hairline)]">
              <h3 className="text-[15px] font-semibold text-[var(--ink)]">Create Project</h3>
              <button
                type="button"
                onClick={() => setShowCreateProject(false)}
                className="p-1 rounded text-[var(--mute)] hover:text-[var(--ink)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!newProjName.trim()) return toast.error("Project name is required");
                createProjectMutation.mutate();
              }}
              className="p-5 space-y-4"
            >
              <div>
                <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Project Name</label>
                <input
                  value={newProjName}
                  onChange={(e) => {
                    setNewProjName(e.target.value);
                    setNewProjSlug(slugify(e.target.value));
                  }}
                  placeholder="Mobile App"
                  className="form-input"
                  required
                />
              </div>
              <div>
                <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Project Slug</label>
                <input
                  value={newProjSlug}
                  onChange={(e) => setNewProjSlug(e.target.value)}
                  placeholder="mobile-app"
                  className="form-input font-mono"
                  required
                />
              </div>
              <div>
                <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Description</label>
                <input
                  value={newProjDesc}
                  onChange={(e) => setNewProjDesc(e.target.value)}
                  placeholder="Feature flags for iOS & Android"
                  className="form-input"
                />
              </div>
              <div className="pt-3 border-t border-[var(--hairline)] flex justify-end gap-2">
                <button type="button" onClick={() => setShowCreateProject(false)} className="btn-secondary-sm h-9 px-4">
                  Cancel
                </button>
                <button type="submit" disabled={createProjectMutation.isPending} className="btn-primary-sm h-9 px-4">
                  {createProjectMutation.isPending ? "Creating..." : "Create Project"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}
