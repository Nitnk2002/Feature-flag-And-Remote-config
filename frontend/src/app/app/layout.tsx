"use client";
import { useUIStore } from "@/store/ui-store";
import { Sidebar } from "@/components/layout/Sidebar";
import { Topbar } from "@/components/layout/Topbar";
import { useEffect, useState } from "react";
import { getAuthToken } from "@/lib/api";

export default function AppLayout({ children }: { children: React.ReactNode }) {
  const { sidebarCollapsed } = useUIStore();
  const sidebarWidth = sidebarCollapsed ? 56 : 240;
  const [isClient, setIsClient] = useState(false);

  useEffect(() => {
    setIsClient(true);
    if (!getAuthToken()) {
      window.location.href = "/login";
    }
  }, []);

  if (!isClient || !getAuthToken()) {
    return null;
  }

  return (
    <div className="min-h-screen" style={{ background: "var(--canvas-soft)" }}>
      <Sidebar />
      <div
        className="flex flex-col min-h-screen transition-[margin-left] duration-200 ease-in-out"
        style={{ marginLeft: sidebarWidth }}
      >
        <Topbar breadcrumbs={[{ label: "Web App" }]} />
        <main className="flex-1 p-6" style={{ background: "var(--canvas-soft)" }}>
          {children}
        </main>
      </div>
    </div>
  );
}
