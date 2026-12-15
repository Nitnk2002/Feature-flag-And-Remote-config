"use client";

import { useEffect, useRef, useState } from "react";
import { motion, useScroll, useTransform, type MotionValue } from "framer-motion";
import { Pause, Play } from "lucide-react";

/**
 * Taste-skill Hero Digit Counter (runs once on load, 1000ms ease-out).
 */
export function AnimatedCounter({
  target,
  decimals = 0,
  suffix = "",
}: {
  target: number;
  decimals?: number;
  suffix?: string;
}) {
  const [display, setDisplay] = useState(0);

  useEffect(() => {
    const prefersReduced =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (prefersReduced) {
      setDisplay(target);
      return;
    }

    const duration = 1000;
    const start = performance.now();
    let raf = 0;

    const tick = (now: number) => {
      const t = Math.min(1, (now - start) / duration);
      // cubic-bezier(0.22, 1, 0.36, 1) approx ease-out quart
      const eased = 1 - Math.pow(1 - t, 3);
      setDisplay(target * eased);
      if (t < 1) {
        raf = requestAnimationFrame(tick);
      } else {
        setDisplay(target);
      }
    };

    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [target]);

  return (
    <>
      {decimals > 0 ? display.toFixed(decimals) : Math.round(display)}
      {suffix}
    </>
  );
}

/**
 * Taste-skill Moment 1: `word-highlight`
 * Scroll-driven statement section where words light up from muted to full ink
 * as the visitor scrolls natively through the section.
 */
function HighlightWord({
  word,
  progress,
  range,
}: {
  word: string;
  progress: MotionValue<number>;
  range: [number, number];
}) {
  const opacity = useTransform(progress, range, [0.22, 1]);
  return (
    <motion.span
      style={{ opacity, color: "var(--ink)" }}
      className="inline-block mr-[0.26em] transition-none"
    >
      {word}
    </motion.span>
  );
}

export function WordHighlightMoment() {
  const containerRef = useRef<HTMLElement | null>(null);
  const { scrollYProgress } = useScroll({
    target: containerRef,
    offset: ["start 0.78", "end 0.45"],
  });

  const statement =
    "Deploy code every hour. Release features when your team is ready. Roll back any flag in milliseconds without touching a pipeline.";
  const words = statement.split(" ");

  return (
    <section
      ref={containerRef}
      className="py-28 px-6 border-b"
      style={{ background: "var(--canvas)", borderColor: "var(--hairline)" }}
    >
      <div className="max-w-4xl mx-auto">
        <p className="caption-mono mb-5" style={{ color: "var(--link)" }}>
          Decouple deploy from release
        </p>
        <p
          className="font-semibold tracking-[-0.035em] leading-[1.22]"
          style={{ fontSize: "clamp(26px, 3.6vw, 42px)" }}
        >
          {words.map((word, idx) => {
            const start = idx / words.length;
            const end = Math.min(1, start + 1 / words.length + 0.06);
            return (
              <HighlightWord
                key={`${word}-${idx}`}
                word={word}
                progress={scrollYProgress}
                range={[start, end]}
              />
            );
          })}
        </p>
      </div>
    </section>
  );
}

/**
 * Taste-skill Moment 2: Software Evaluation Hub Diagram
 * 1 input (SDK Client) -> Central Processor (FlagFlow Engine) -> 3 parallel lanes (Dev, Preview, Prod)
 * with smooth 3.2s linear pulse dots and a corner Pause/Play control (motion.md rule).
 */
export function EvaluationPipelineDiagram() {
  const [paused, setPaused] = useState(false);

  const lanes = [
    { label: "Development", sub: "100% rollout · 0.9ms", color: "#38bdf8", y: 34, delay: 0 },
    { label: "Preview", sub: "Targeting rules · 1.1ms", color: "#fbbf24", y: 90, delay: 0.7 },
    { label: "Production", sub: "SHA-256 canary · 1.4ms", color: "#34d399", y: 146, delay: 1.4 },
  ];

  return (
    <div
      className="rounded-xl border overflow-hidden mb-10"
      style={{
        background: "var(--code-bg)",
        borderColor: "var(--code-border)",
        boxShadow: "var(--shadow-4)",
      }}
    >
      {/* Header bar with required Pause/Play toggle */}
      <div
        className="flex items-center justify-between px-4 py-2.5 border-b"
        style={{ background: "var(--code-surface)", borderColor: "var(--code-border)" }}
      >
        <div className="flex items-center gap-2">
          <span className="w-2 h-2 rounded-full" style={{ background: paused ? "#94a3b8" : "#34d399" }} />
          <span className="caption-mono" style={{ color: "var(--code-mute)" }}>
            LIVE EVALUATION ARCHITECTURE · REDIS + SHA-256
          </span>
        </div>
        <button
          type="button"
          onClick={() => setPaused((p) => !p)}
          aria-label={paused ? "Resume architecture animation" : "Pause architecture animation"}
          className="inline-flex items-center gap-1.5 px-2.5 h-7 rounded text-[11px] font-mono border transition-colors cursor-pointer"
          style={{
            borderColor: "rgba(255,255,255,0.14)",
            color: "rgba(243,244,246,0.8)",
            background: "rgba(255,255,255,0.04)",
          }}
        >
          {paused ? <Play className="w-3 h-3" /> : <Pause className="w-3 h-3" />}
          {paused ? "Play" : "Pause"}
        </button>
      </div>

      {/* Responsive Diagram Body */}
      <div className="p-6 grid grid-cols-1 md:grid-cols-[180px_1fr_210px] items-center gap-4">
        {/* Input Node */}
        <div
          className="rounded-lg p-3.5 border text-left"
          style={{ background: "var(--code-surface)", borderColor: "rgba(56, 189, 248, 0.3)" }}
        >
          <div className="text-[11px] font-mono uppercase mb-1" style={{ color: "#38bdf8" }}>
            Input Request
          </div>
          <div className="text-[14px] font-semibold" style={{ color: "#f8fafc" }}>
            SDK Client
          </div>
          <div className="text-[11px] font-mono mt-1" style={{ color: "rgba(243,244,246,0.55)" }}>
            X-API-KEY · userId
          </div>
        </div>

        {/* Center SVG Hub + 3 Animated Lanes */}
        <div className="w-full overflow-hidden">
          <svg
            viewBox="0 0 420 180"
            className="w-full h-[160px]"
            role="img"
            aria-label="FlagFlow evaluation hub routing SDK requests through Redis cache to Development, Preview, and Production environments"
          >
            {/* Left input connector */}
            <path d="M 10 90 L 145 90" stroke="rgba(255,255,255,0.18)" strokeWidth="1.5" fill="none" />
            {!paused && (
              <motion.circle
                r="3.5"
                fill="#38bdf8"
                initial={{ cx: 14, cy: 90, opacity: 0.2 }}
                animate={{ cx: [14, 142], opacity: [0.2, 1, 0.2] }}
                transition={{ duration: 2.2, repeat: Infinity, ease: "linear" }}
              />
            )}

            {/* Central Engine Node */}
            <rect
              x="145"
              y="58"
              width="126"
              height="64"
              rx="8"
              fill="#181b22"
              stroke="#0070f3"
              strokeWidth="1.5"
            />
            <text x="208" y="86" textAnchor="middle" fill="#f8fafc" fontSize="12" fontWeight="600" fontFamily="var(--font-sans)">
              FlagFlow Engine
            </text>
            <text x="208" y="104" textAnchor="middle" fill="#38bdf8" fontSize="10" fontFamily="var(--font-mono)">
              Redis · Lua · SHA-256
            </text>

            {/* Three parallel output branches */}
            {lanes.map((lane) => (
              <g key={lane.label}>
                <path
                  d={`M 271 90 C 315 90, 325 ${lane.y}, 410 ${lane.y}`}
                  stroke="rgba(255,255,255,0.16)"
                  strokeWidth="1.5"
                  fill="none"
                />
                {!paused && (
                  <motion.circle
                    r="3.5"
                    fill={lane.color}
                    initial={{ cx: 274, cy: 90, opacity: 0 }}
                    animate={{
                      cx: [274, 318, 360, 406],
                      cy: [90, 90, lane.y, lane.y],
                      opacity: [0, 1, 1, 0],
                    }}
                    transition={{
                      duration: 3.2,
                      delay: lane.delay,
                      repeat: Infinity,
                      ease: "linear",
                    }}
                  />
                )}
              </g>
            ))}
          </svg>
        </div>

        {/* Output Environment Cards */}
        <div className="space-y-2.5">
          {lanes.map((lane) => (
            <div
              key={lane.label}
              className="rounded-lg px-3 py-2 border flex items-center justify-between gap-2"
              style={{ background: "var(--code-surface)", borderColor: "rgba(255,255,255,0.1)" }}
            >
              <div>
                <div className="text-[12px] font-semibold" style={{ color: "#f8fafc" }}>
                  {lane.label}
                </div>
                <div className="text-[10.5px] font-mono" style={{ color: "rgba(243,244,246,0.55)" }}>
                  {lane.sub}
                </div>
              </div>
              <span className="w-2 h-2 rounded-full flex-shrink-0" style={{ background: lane.color }} />
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
