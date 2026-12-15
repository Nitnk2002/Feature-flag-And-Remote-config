"use client";

import { useEffect, useState } from "react";
import { useTheme } from "next-themes";
import { Moon, Sun } from "lucide-react";
import { cn } from "@/lib/utils";

interface ThemeToggleProps {
  className?: string;
  showLabel?: boolean;
}

export function ThemeToggle({ className, showLabel = false }: ThemeToggleProps) {
  const { resolvedTheme, setTheme } = useTheme();
  const [mounted, setMounted] = useState(false);

  useEffect(() => {
    setMounted(true);
  }, []);

  const isDark = mounted && resolvedTheme === "dark";

  const handleToggle = () => {
    setTheme(isDark ? "light" : "dark");
  };

  return (
    <button
      type="button"
      onClick={handleToggle}
      aria-label={isDark ? "Switch to light mode" : "Switch to dark mode"}
      title={isDark ? "Switch to light mode" : "Switch to dark mode"}
      className={cn(
        "inline-flex items-center justify-center gap-1.5 h-8 rounded-[var(--radius-sm)] border border-[var(--hairline)] bg-[var(--canvas-soft)] text-[var(--mute)] hover:text-[var(--ink)] hover:border-[var(--hairline-strong)] active:scale-[0.98] transition-all cursor-pointer",
        showLabel ? "px-2.5 text-[12px] font-medium" : "w-8",
        className
      )}
    >
      {mounted ? (
        isDark ? (
          <Sun className="w-3.5 h-3.5 flex-shrink-0" strokeWidth={1.75} />
        ) : (
          <Moon className="w-3.5 h-3.5 flex-shrink-0" strokeWidth={1.75} />
        )
      ) : (
        <span className="w-3.5 h-3.5 inline-block" />
      )}
      {showLabel && <span>{isDark ? "Light" : "Dark"}</span>}
    </button>
  );
}
