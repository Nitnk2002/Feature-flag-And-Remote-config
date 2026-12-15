"use client";
import { cn } from "@/lib/utils";
import type { Environment } from "@/types";

interface StatusBadgeProps {
  status: "enabled" | "disabled" | "pending" | "archived";
  className?: string;
}

export function StatusBadge({ status, className }: StatusBadgeProps) {
  const configs = {
    enabled: {
      label: "Enabled",
      dot: "bg-[var(--success)]",
      cls: "bg-[var(--success-soft)] text-[var(--success-deep)] border-[var(--success-border)]",
    },
    disabled: {
      label: "Disabled",
      dot: "bg-[var(--mute)]",
      cls: "bg-[var(--canvas-soft)] text-[var(--mute)] border-[var(--hairline)]",
    },
    pending: {
      label: "Pending",
      dot: "bg-[var(--warning)]",
      cls: "bg-[var(--warning-soft)] text-[var(--warning-deep)] border-[var(--warning-border)]",
    },
    archived: {
      label: "Archived",
      dot: "bg-[var(--hairline-strong)]",
      cls: "bg-[var(--canvas-soft)] text-[var(--mute)] border-[var(--hairline)]",
    },
  };

  const cfg = configs[status] ?? configs.disabled;

  return (
    <span
      className={cn(
        "inline-flex items-center gap-1.5 px-2 py-0.5 rounded-full text-[11px] font-medium border leading-4",
        cfg.cls,
        className
      )}
    >
      <span className={cn("w-1.5 h-1.5 rounded-full flex-shrink-0", cfg.dot)} />
      {cfg.label}
    </span>
  );
}

interface EnvBadgeProps {
  env: Environment;
  size?: "sm" | "md";
  className?: string;
}

export function EnvBadge({ env, size = "md", className }: EnvBadgeProps) {
  const configs: Record<Environment, { label: string; cls: string }> = {
    production: {
      label: "PROD",
      cls: "bg-[var(--error-soft)] text-[var(--error-deep)] border-[var(--error-border)]",
    },
    staging: {
      label: "STG",
      cls: "bg-[var(--warning-soft)] text-[var(--warning-deep)] border-[var(--warning-border)]",
    },
    development: {
      label: "DEV",
      cls: "bg-[var(--link-bg-soft)] text-[var(--link-deep)] border-[var(--link-border)]",
    },
  };

  const cfg = configs[env] ?? { label: env.toUpperCase(), cls: "bg-[var(--canvas-soft)] text-[var(--mute)] border-[var(--hairline)]" };

  return (
    <span
      className={cn(
        "inline-flex items-center font-mono font-medium border rounded",
        size === "sm" ? "text-[10px] px-1.5 py-0.5 leading-3" : "text-[11px] px-2 py-0.5 leading-4",
        cfg.cls,
        className
      )}
    >
      {cfg.label}
    </span>
  );
}
