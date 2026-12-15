"use client";
import { motion } from "framer-motion";
import { cn } from "@/lib/utils";
import type { Environment } from "@/types";

interface FlagToggleProps {
  enabled: boolean;
  environment?: Environment;
  size?: "sm" | "md";
  disabled?: boolean;
  loading?: boolean;
  onToggle?: () => void;
  className?: string;
}

export function FlagToggle({
  enabled,
  environment,
  size = "md",
  disabled = false,
  loading = false,
  onToggle,
  className,
}: FlagToggleProps) {
  const isSmall = size === "sm";
  const trackW = isSmall ? "w-8" : "w-11";
  const trackH = isSmall ? "h-4" : "h-6";
  const thumbSize = isSmall ? "w-3 h-3" : "w-4 h-4";
  const translateX = isSmall ? 16 : 20;

  return (
    <button
      onClick={onToggle}
      disabled={disabled || loading}
      className={cn(
        "relative rounded-full transition-colors duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ink)] focus-visible:ring-offset-1",
        trackW,
        trackH,
        disabled && "opacity-40 cursor-not-allowed",
        loading && "opacity-60 cursor-wait",
        className
      )}
      style={{
        background: enabled ? "var(--link)" : "var(--hairline-strong)",
      }}
      role="switch"
      aria-checked={enabled}
    >
      {loading ? (
        <div className="absolute inset-0 flex items-center justify-center">
          <div className="w-3 h-3 rounded-full border-2 border-white/40 border-t-white animate-spin" />
        </div>
      ) : (
        <motion.div
          className={cn("absolute top-1/2 -translate-y-1/2 rounded-full bg-white shadow-sm", thumbSize)}
          animate={{ x: enabled ? translateX - (isSmall ? 2 : 6) : 2 }}
          transition={{ type: "spring", stiffness: 700, damping: 35 }}
        />
      )}
    </button>
  );
}
