import { create } from "zustand";
import { persist } from "zustand/middleware";
import type { Environment } from "@/types";

interface UIStore {
  sidebarCollapsed: boolean;
  commandPaletteOpen: boolean;
  activeEnvironment: Environment;
  setSidebarCollapsed: (v: boolean) => void;
  toggleSidebar: () => void;
  setCommandPaletteOpen: (v: boolean) => void;
  setActiveEnvironment: (env: Environment) => void;
}

export const useUIStore = create<UIStore>()(
  persist(
    (set) => ({
      sidebarCollapsed: false,
      commandPaletteOpen: false,
      activeEnvironment: "production",
      setSidebarCollapsed: (v) => set({ sidebarCollapsed: v }),
      toggleSidebar: () => set((s) => ({ sidebarCollapsed: !s.sidebarCollapsed })),
      setCommandPaletteOpen: (v) => set({ commandPaletteOpen: v }),
      setActiveEnvironment: (env) => set({ activeEnvironment: env }),
    }),
    {
      name: "flagflow-ui",
      partialize: (s) => ({
        sidebarCollapsed: s.sidebarCollapsed,
        activeEnvironment: s.activeEnvironment,
      }),
    }
  )
);
