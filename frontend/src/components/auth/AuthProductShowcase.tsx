"use client";

import { useState } from "react";
import { motion } from "framer-motion";
import { SyntaxHighlight } from "@/components/shared/SyntaxHighlight";

interface AuthProductShowcaseProps {
  mode: "login" | "register";
}

const EASE_ENTER = [0.22, 1, 0.36, 1] as const;

export function AuthProductShowcase({ mode }: AuthProductShowcaseProps) {
  const [env, setEnv] = useState<"dev" | "staging" | "prod">("prod");
  const [flags, setFlags] = useState({
    "new-checkout-flow": true,
    "instant-rollback": true,
    "ai-search-v2": false,
  });

  const toggleFlag = (key: keyof typeof flags) => {
    setFlags((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const liveJson = `{
  "environment": "${env}",
  "latencyMs": ${env === "prod" ? 1.4 : 0.9},
  "flags": {
    "new-checkout-flow": ${flags["new-checkout-flow"]},
    "instant-rollback": ${flags["instant-rollback"]},
    "ai-search-v2": ${flags["ai-search-v2"]}
  }
}`;

  return (
    <div
      className="hidden lg:flex flex-col justify-between p-7 xl:p-10 border-r relative overflow-hidden h-full"
      style={{
        background: "var(--code-bg)",
        borderColor: "var(--code-border)",
        color: "var(--code-ink)",
      }}
    >
      {/* Subtle architectural grid ground (developer tool, no violet) */}
      <div
        className="pointer-events-none absolute inset-0 opacity-[0.07]"
        style={{
          backgroundImage:
            "linear-gradient(to right, rgba(255,255,255,0.22) 1px, transparent 1px), linear-gradient(to bottom, rgba(255,255,255,0.22) 1px, transparent 1px)",
          backgroundSize: "40px 40px",
        }}
      />
      <div
        className="pointer-events-none absolute -top-24 -left-24 w-80 h-80 rounded-full opacity-20 blur-3xl"
        style={{ background: "radial-gradient(circle, #0070f3 0%, transparent 70%)" }}
      />

      {/* Top headline */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, ease: EASE_ENTER }}
        className="relative z-10 max-w-md"
      >
        <div
          className="inline-flex items-center gap-2 px-2.5 py-1 rounded-md text-[11px] font-mono mb-3 border"
          style={{
            background: "rgba(56, 189, 248, 0.1)",
            borderColor: "rgba(56, 189, 248, 0.25)",
            color: "#38bdf8",
          }}
        >
          <span className="w-1.5 h-1.5 rounded-full bg-[#34d399]" />
          DETERMINISTIC SHA-256 EVALUATION ENGINE
        </div>

        <h2
          className="text-[24px] xl:text-[26px] font-semibold leading-[1.18] tracking-[-0.03em] mb-2"
          style={{ color: "#f8fafc" }}
        >
          {mode === "login"
            ? "Release features without redeploying."
            : "Ship your first flag in under 2 minutes."}
        </h2>
        <p className="text-[13.5px] leading-[1.55]" style={{ color: "rgba(243, 244, 246, 0.65)" }}>
          Toggle rollouts per environment, target users by attributes, and serve from Redis in under 2ms.
        </p>
      </motion.div>

      {/* Interactive Product Preview Window */}
      <motion.div
        initial={{ opacity: 0, scale: 0.985 }}
        animate={{ opacity: 1, scale: 1 }}
        transition={{ duration: 0.55, delay: 0.08, ease: EASE_ENTER }}
        className="relative z-10 my-4 rounded-xl overflow-hidden border"
        style={{
          background: "var(--code-surface)",
          borderColor: "rgba(255,255,255,0.12)",
          boxShadow: "0 18px 36px -12px rgba(0, 0, 0, 0.55)",
        }}
      >
        {/* Window Header + Env Switcher */}
        <div
          className="flex items-center justify-between px-3.5 py-2 border-b"
          style={{ borderColor: "rgba(255,255,255,0.08)", background: "rgba(255,255,255,0.02)" }}
        >
          <div className="flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full bg-[#ef4444]/75" />
            <span className="w-2.5 h-2.5 rounded-full bg-[#f59e0b]/75" />
            <span className="w-2.5 h-2.5 rounded-full bg-[#22c55e]/75" />
            <span className="ml-2 text-[11px] font-mono" style={{ color: "rgba(243,244,246,0.5)" }}>
              flagflow / live-evaluator
            </span>
          </div>

          <div
            className="flex items-center gap-0.5 p-0.5 rounded-md border"
            style={{ borderColor: "rgba(255,255,255,0.1)", background: "rgba(0,0,0,0.3)" }}
          >
            {(["dev", "staging", "prod"] as const).map((item) => (
              <button
                key={item}
                type="button"
                onClick={() => setEnv(item)}
                className="px-2 py-0.5 rounded text-[10.5px] font-mono uppercase transition-colors cursor-pointer"
                style={{
                  background: env === item ? "#0070f3" : "transparent",
                  color: env === item ? "#ffffff" : "rgba(243,244,246,0.5)",
                }}
              >
                {item}
              </button>
            ))}
          </div>
        </div>

        {/* Interactive Flag Rows */}
        <div className="divide-y" style={{ borderColor: "rgba(255,255,255,0.06)" }}>
          {(Object.keys(flags) as Array<keyof typeof flags>).map((key) => {
            const on = flags[key];
            return (
              <div
                key={key}
                className="flex items-center justify-between px-3.5 py-2 hover:bg-white/[0.02] transition-colors"
                style={{ borderColor: "rgba(255,255,255,0.06)" }}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <span
                    className="w-1.5 h-1.5 rounded-full flex-shrink-0"
                    style={{ background: on ? "#34d399" : "#64748b" }}
                  />
                  <span className="text-[12px] font-mono truncate" style={{ color: "#f3f4f6" }}>
                    {key}
                  </span>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={on}
                  aria-label={`Toggle ${key}`}
                  onClick={() => toggleFlag(key)}
                  className="relative w-8 h-4 rounded-full transition-colors cursor-pointer flex-shrink-0 flex items-center px-0.5"
                  style={{ background: on ? "#0070f3" : "rgba(255,255,255,0.16)" }}
                >
                  <motion.span
                    layout
                    transition={{ duration: 0.16, ease: [0.2, 0.8, 0.2, 1] }}
                    className="block w-3 h-3 rounded-full bg-white shadow-sm"
                    style={{ marginLeft: on ? "auto" : 0 }}
                  />
                </button>
              </div>
            );
          })}
        </div>

        {/* Animated Evaluation Pipeline Diagram */}
        <div
          className="px-3.5 py-2 border-y flex items-center justify-between gap-2 text-[10.5px] font-mono"
          style={{ borderColor: "rgba(255,255,255,0.08)", background: "rgba(0,0,0,0.22)" }}
        >
          <span className="px-2 py-0.5 rounded border border-white/10 text-[#38bdf8]">SDK Client</span>
          <div className="flex-1 h-3 relative flex items-center">
            <div className="w-full h-px bg-white/15" />
            <motion.span
              className="absolute w-1.5 h-1.5 rounded-full bg-[#38bdf8]"
              animate={{ left: ["0%", "92%"], opacity: [0.2, 1, 0.2] }}
              transition={{ duration: 2.6, repeat: Infinity, ease: "linear" }}
            />
          </div>
          <span className="px-2 py-0.5 rounded border border-white/10 text-[#34d399]">Redis Cache</span>
          <div className="flex-1 h-3 relative flex items-center">
            <div className="w-full h-px bg-white/15" />
            <motion.span
              className="absolute w-1.5 h-1.5 rounded-full bg-[#34d399]"
              animate={{ left: ["0%", "92%"], opacity: [0.2, 1, 0.2] }}
              transition={{ duration: 2.6, delay: 0.9, repeat: Infinity, ease: "linear" }}
            />
          </div>
          <span className="px-2 py-0.5 rounded border border-white/10 text-[#fbbf24] uppercase">{env}</span>
        </div>

        {/* Colourful Live JSON Output */}
        <div className="px-3.5 py-3 text-[11.5px] leading-[1.5] overflow-x-auto">
          <SyntaxHighlight code={liveJson} language="json" />
        </div>
      </motion.div>

      {/* Hard facts footer */}
      <div className="relative z-10 grid grid-cols-3 gap-4 pt-3.5 border-t" style={{ borderColor: "rgba(255,255,255,0.08)" }}>
        {[
          { stat: "<2ms", label: "Redis evaluation" },
          { stat: "SHA-256", label: "Key & rollout hash" },
          { stat: "100%", label: "Audit log coverage" },
        ].map((item) => (
          <div key={item.label}>
            <div className="text-[15px] font-semibold font-mono" style={{ color: "#f8fafc" }}>
              {item.stat}
            </div>
            <div className="text-[11.5px] mt-0.5" style={{ color: "rgba(243,244,246,0.55)" }}>
              {item.label}
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
