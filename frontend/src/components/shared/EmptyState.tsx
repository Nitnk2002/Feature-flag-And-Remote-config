"use client";
import { cn } from "@/lib/utils";

interface EmptyStateProps {
  icon?: React.ReactNode;
  title: string;
  description?: string;
  action?: React.ReactNode;
  className?: string;
}

export function EmptyState({ icon, title, description, action, className }: EmptyStateProps) {
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center text-center rounded-lg bg-[var(--canvas-soft)] border border-[var(--hairline)] py-12 px-8",
        className
      )}
    >
      {icon && (
        <div className="w-10 h-10 rounded-lg bg-[var(--canvas-soft-2)] border border-[var(--hairline)] flex items-center justify-center text-[var(--mute)] mb-4">
          {icon}
        </div>
      )}
      <p className="text-sm font-medium text-[var(--ink)] mb-1">{title}</p>
      {description && (
        <p className="text-sm text-[var(--mute)] max-w-xs leading-5">{description}</p>
      )}
      {action && <div className="mt-5">{action}</div>}
    </div>
  );
}

export function SkeletonRow() {
  return (
    <div className="flex items-center gap-4 p-4 border-b border-[var(--hairline)] animate-pulse">
      <div className="h-4 w-1/4 bg-[var(--canvas-soft-2)] rounded" />
      <div className="h-4 w-1/4 bg-[var(--canvas-soft-2)] rounded" />
      <div className="h-4 w-1/4 bg-[var(--canvas-soft-2)] rounded" />
      <div className="h-4 w-1/4 bg-[var(--canvas-soft-2)] rounded" />
    </div>
  );
}
