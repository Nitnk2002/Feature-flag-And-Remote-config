"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Search, Bell, ChevronRight, X, ArrowRight } from "lucide-react";
import { useUIStore } from "@/store/ui-store";
import { ThemeToggle } from "@/components/ThemeToggle";
import type { Environment } from "@/types";
import { getAuthUser } from "@/lib/api";

interface TopbarProps {
  breadcrumbs?: { label: string; href?: string }[];
}

const environments: Environment[] = ["development", "staging", "production"];

export function Topbar({ breadcrumbs = [] }: TopbarProps) {
  const router = useRouter();
  const { activeEnvironment, setActiveEnvironment } = useUIStore();
  const [authUser, setAuthUser] = useState<any>(null);
  const [searchOpen, setSearchOpen] = useState(false);
  const [query, setQuery] = useState("");

  useEffect(() => {
    setAuthUser(getAuthUser());
  }, []);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        setSearchOpen((prev) => !prev);
      } else if (e.key === "Escape") {
        setSearchOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  const orgSlug = authUser?.orgSlug || "acme";
  const projectSlug = authUser?.projectSlug || "web-app";
  const basePath = `/app/${orgSlug}/${projectSlug}`;
  const dashboardHref = `${basePath}/dashboard`;

  const initials = authUser?.name
    ? authUser.name.split(" ").map((n: string) => n[0]).join("").slice(0, 2).toUpperCase()
    : "U";

  const envLabels: Record<Environment, string> = {
    development: "Dev",
    staging: "Preview",
    production: "Production",
  };

  const quickLinks = [
    { label: "Dashboard", section: "Overview", href: `${basePath}/dashboard` },
    { label: "Feature Flags", section: "Flags", href: `${basePath}/flags` },
    { label: "Create Feature Flag", section: "Flags", href: `${basePath}/flags/new` },
    { label: "Remote Config", section: "Config", href: `${basePath}/config` },
    { label: "Live Demo", section: "Testing", href: `${basePath}/demo` },
    { label: "Analytics", section: "Insights", href: `${basePath}/analytics` },
    { label: "Audit Logs", section: "Security", href: `${basePath}/audit-logs` },
    { label: "API Keys", section: "Security", href: `${basePath}/api-keys` },
    { label: "Integration Docs", section: "Developers", href: `${basePath}/docs` },
    { label: "Team Members", section: "Settings", href: `${basePath}/settings/team` },
    { label: "Billing & Plans", section: "Settings", href: `${basePath}/settings/billing` },
    { label: "Project Settings", section: "Settings", href: `${basePath}/settings` },
    { label: "Your Profile", section: "Account", href: `${basePath}/profile` },
  ];

  const filteredLinks = quickLinks.filter(
    (item) =>
      !query.trim() ||
      item.label.toLowerCase().includes(query.toLowerCase()) ||
      item.section.toLowerCase().includes(query.toLowerCase())
  );

  const navigateTo = (href: string) => {
    setSearchOpen(false);
    setQuery("");
    router.push(href);
  };

  return (
    <>
      <header
        className="h-16 border-b border-[var(--hairline)] bg-[var(--canvas)] flex items-center justify-between px-5 sticky top-0 z-30"
        style={{ boxShadow: "0 1px 0 var(--hairline)" }}
      >
        {/* Breadcrumb */}
        <div className="flex items-center gap-1 text-sm min-w-0">
          <Link href={dashboardHref} className="text-[var(--mute)] hover:text-[var(--ink)] transition-colors font-medium text-[13px]">
            FlagFlow
          </Link>
          {breadcrumbs.map((bc, i) => (
            <span key={i} className="flex items-center gap-1 min-w-0">
              <ChevronRight className="w-3.5 h-3.5 text-[var(--hairline-strong)] flex-shrink-0" strokeWidth={1.5} />
              {bc.href ? (
                <Link
                  href={bc.href}
                  className={
                    i === breadcrumbs.length - 1
                      ? "text-[var(--ink)] font-medium text-[13px] truncate"
                      : "text-[var(--mute)] text-[13px] hover:text-[var(--ink)] transition-colors truncate"
                  }
                >
                  {bc.label}
                </Link>
              ) : (
                <span
                  className={
                    i === breadcrumbs.length - 1
                      ? "text-[var(--ink)] font-medium text-[13px] truncate"
                      : "text-[var(--mute)] text-[13px] truncate"
                  }
                >
                  {bc.label}
                </span>
              )}
            </span>
          ))}
        </div>

        {/* Right side */}
        <div className="flex items-center gap-2 flex-shrink-0">
          {/* Environment Switcher */}
          <div className="flex items-center gap-0.5 p-0.5 rounded-[var(--radius-sm)] border border-[var(--hairline)] bg-[var(--canvas-soft)]">
            {environments.map((env) => (
              <button
                key={env}
                onClick={() => setActiveEnvironment(env)}
                className={`px-2.5 h-6 rounded-[4px] text-[12px] font-medium transition-all duration-100 cursor-pointer ${
                  activeEnvironment === env
                    ? "bg-[var(--canvas)] text-[var(--ink)] shadow-[var(--shadow-1)]"
                    : "text-[var(--mute)] hover:text-[var(--body)]"
                }`}
              >
                {envLabels[env]}
              </button>
            ))}
          </div>

          {/* Search */}
          <button
            type="button"
            onClick={() => setSearchOpen(true)}
            className="flex items-center gap-2 px-3 h-8 rounded-[var(--radius-sm)] border border-[var(--hairline)] bg-[var(--canvas-soft)] text-[var(--mute)] hover:border-[var(--hairline-strong)] hover:text-[var(--body)] transition-all text-[13px] cursor-pointer"
          >
            <Search className="w-3.5 h-3.5 flex-shrink-0" strokeWidth={1.5} />
            <span>Search...</span>
            <kbd className="ml-1 hidden sm:inline-flex items-center px-1 rounded border border-[var(--hairline)] text-[10px] font-mono text-[var(--mute)] bg-[var(--canvas)]">⌘K</kbd>
          </button>

          {/* Theme Toggle */}
          <ThemeToggle />

          {/* Notifications */}
          <button
            type="button"
            onClick={() => router.push(`${basePath}/audit-logs`)}
            aria-label="Recent activity notifications"
            title="View recent activity"
            className="w-8 h-8 rounded-[var(--radius-sm)] border border-[var(--hairline)] bg-[var(--canvas-soft)] flex items-center justify-center text-[var(--mute)] hover:text-[var(--body)] hover:border-[var(--hairline-strong)] transition-all relative cursor-pointer"
          >
            <Bell className="w-3.5 h-3.5" strokeWidth={1.5} />
            <span className="absolute top-1.5 right-1.5 w-1.5 h-1.5 rounded-full bg-[var(--link)]" />
          </button>

          {/* Profile */}
          <Link href={`${basePath}/profile`}>
            <div className="w-8 h-8 rounded-full bg-[var(--canvas-soft-2)] border border-[var(--hairline)] flex items-center justify-center text-[var(--ink)] text-[12px] font-semibold cursor-pointer hover:border-[var(--hairline-strong)] transition-colors">
              {initials}
            </div>
          </Link>
        </div>
      </header>

      {/* Quick Search Modal (Ctrl/⌘ + K) */}
      {searchOpen && (
        <div
          className="fixed inset-0 z-50 flex items-start justify-center pt-24 p-4 bg-black/45 backdrop-blur-[2px]"
          onClick={() => setSearchOpen(false)}
        >
          <div
            className="w-full max-w-lg rounded-xl overflow-hidden border border-[var(--hairline)] bg-[var(--canvas)]"
            style={{ boxShadow: "var(--shadow-5)" }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="relative flex items-center border-b border-[var(--hairline)]">
              <Search className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-[var(--mute)]" strokeWidth={1.5} />
              <input
                autoFocus
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === "Enter" && filteredLinks.length > 0) {
                    navigateTo(filteredLinks[0].href);
                  }
                }}
                placeholder="Jump to page (flags, config, audit logs, api keys...)"
                className="w-full h-12 pl-10 pr-10 bg-transparent text-[14px] text-[var(--ink)] placeholder:text-[var(--mute)] focus:outline-none"
              />
              <button
                type="button"
                onClick={() => setSearchOpen(false)}
                aria-label="Close search"
                className="absolute right-3 top-1/2 -translate-y-1/2 p-1 rounded text-[var(--mute)] hover:text-[var(--ink)] hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
              >
                <X className="w-4 h-4" strokeWidth={1.5} />
              </button>
            </div>

            <div className="max-h-72 overflow-y-auto py-1.5">
              {filteredLinks.length === 0 ? (
                <div className="px-4 py-8 text-center text-[13px] text-[var(--mute)]">
                  No matching pages for &ldquo;{query}&rdquo;
                </div>
              ) : (
                filteredLinks.map((item) => (
                  <button
                    key={item.href}
                    type="button"
                    onClick={() => navigateTo(item.href)}
                    className="w-full flex items-center justify-between px-4 py-2.5 text-left hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      <span className="text-[13px] font-medium text-[var(--ink)]">{item.label}</span>
                      <span className="text-[11px] text-[var(--mute)]">{item.section}</span>
                    </div>
                    <ArrowRight className="w-3.5 h-3.5 text-[var(--mute)] flex-shrink-0" strokeWidth={1.5} />
                  </button>
                ))
              )}
            </div>

            <div className="px-4 py-2 border-t border-[var(--hairline)] bg-[var(--canvas-soft)] flex items-center justify-between text-[11px] text-[var(--mute)]">
              <span>Press Enter to open top result</span>
              <span>Esc to close</span>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
