"use client";
import { useState, useEffect } from "react";
import { motion, AnimatePresence } from "framer-motion";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch, getAuthUser } from "@/lib/api";
import {
  PlayCircle,
  ShoppingCart,
  RefreshCcw,
  Zap,
  CheckCircle2,
  Server,
  Radio,
  Sparkles,
  Tag,
} from "lucide-react";
import { SyntaxHighlight } from "@/components/shared/SyntaxHighlight";
import { useUIStore } from "@/store/ui-store";
import { toast } from "sonner";

const EASE_ENTER = [0.22, 1, 0.36, 1] as const;
const DEMO_USERS = ["user_104", "user_219", "user_482", "user_731", "user_889", "user_950"];

export default function DemoPage() {
  const queryClient = useQueryClient();
  const { activeEnvironment } = useUIStore();
  const [isClient, setIsClient] = useState(false);
  const [authUser, setAuthUser] = useState<any>(null);
  const [autoTraffic, setAutoTraffic] = useState(false);
  const [pulseCount, setPulseCount] = useState(0);
  const [lastOrderMsg, setLastOrderMsg] = useState<string | null>(null);
  const [lastLatencyMs, setLastLatencyMs] = useState<string>("1.2ms");
  const [trafficEvents, setTrafficEvents] = useState<
    { id: number; user: string; flag: string; result: boolean; ms: string }[]
  >([]);

  useEffect(() => {
    setIsClient(true);
    setAuthUser(getAuthUser());
  }, []);

  const projectId = authUser?.projectId || "default";
  const env = activeEnvironment || "development";

  // Live poll every 2 seconds
  const { data: flags = [], refetch: refetchFlags, isFetching: isFetchingFlags } = useQuery({
    queryKey: ["flags", projectId, "demo"],
    queryFn: () => apiFetch(`/projects/${projectId}/flags`),
    enabled: !!authUser,
    refetchInterval: 2000,
  });

  const { data: configs = [], isFetching: isFetchingConfigs } = useQuery({
    queryKey: ["configs", projectId, "demo"],
    queryFn: () => apiFetch(`/projects/${projectId}/remote-configs`),
    enabled: !!authUser,
    refetchInterval: 2000,
  });

  const toggleFlagMutation = useMutation({
    mutationFn: async (params: { flag: any; enabled: boolean }) => {
      const updatedEnv = params.flag.environments.map((e: any) =>
        e.environment === env ? { ...e, enabled: params.enabled } : e
      );
      return apiFetch(`/projects/${projectId}/flags/${params.flag.key}`, {
        method: "PUT",
        body: JSON.stringify({ ...params.flag, environments: updatedEnv }),
      });
    },
    onSuccess: (_, vars) => {
      queryClient.invalidateQueries({ queryKey: ["flags", projectId] });
      toast.success(`'${vars.flag.key}' ${vars.enabled ? "enabled" : "disabled"} in ${env}`);
    },
  });

  // 1. Evaluate flags
  const newButtonFlag = flags.find((f: any) => f.key === "new-button");
  const isNewButtonEnabled =
    newButtonFlag?.environments?.find((e: any) => e.environment === env)?.enabled ?? false;

  const promoBannerFlag = flags.find((f: any) => f.key === "promo-banner");
  const isPromoBannerEnabled =
    promoBannerFlag?.environments?.find((e: any) => e.environment === env)?.enabled ?? false;

  // 2. Evaluate remote configs
  const maxLoginConfig = configs.find((c: any) => c.key === "max_login");
  const maxLogins =
    maxLoginConfig?.environments?.find((e: any) => e.environment === env)?.value ?? 3;

  const discountConfig = configs.find((c: any) => c.key === "checkout_discount_pct");
  const discountPct = Number(
    discountConfig?.environments?.find((e: any) => e.environment === env)?.value ?? 0
  );

  const bannerTextConfig = configs.find((c: any) => c.key === "welcome_banner_text");
  const bannerText = String(
    bannerTextConfig?.environments?.find((e: any) => e.environment === env)?.value ??
      "Launch Special: 20% off Pro workspaces today!"
  );

  const subtotal = 49.0;
  const discountVal = isPromoBannerEnabled && discountPct > 0 ? (subtotal * discountPct) / 100 : 0;
  const total = Math.max(0, subtotal - discountVal);

  // Evaluate flag explicitly to increment analytics and trigger live pipeline animation
  const evaluateFlag = async (key: string, fromClick = false) => {
    const start = performance.now();
    try {
      await apiFetch(`/projects/${projectId}/flags/${key}/evaluate`, { method: "POST" });
      const elapsed = Math.max(0.8, performance.now() - start).toFixed(1);
      setLastLatencyMs(`${elapsed}ms`);
      setPulseCount((c) => c + 1);

      const randomUser = DEMO_USERS[Math.floor(Math.random() * DEMO_USERS.length)];
      setTrafficEvents((prev) => [
        {
          id: Date.now() + Math.random(),
          user: fromClick ? "you" : randomUser,
          flag: key,
          result: key === "new-button" ? isNewButtonEnabled : isPromoBannerEnabled,
          ms: `${elapsed}ms`,
        },
        ...prev.slice(0, 2),
      ]);

      if (fromClick) {
        setLastOrderMsg(
          isNewButtonEnabled
            ? `Express Purchase ($${total.toFixed(2)}) evaluated via new-button!`
            : `Standard Order ($${total.toFixed(2)}) submitted.`
        );
        setTimeout(() => setLastOrderMsg(null), 2800);
      }
      refetchFlags();
    } catch {
      // ignore demo errors if flag hasn't been created yet
    }
  };

  // Auto-traffic simulator
  useEffect(() => {
    if (!autoTraffic) return;
    const interval = setInterval(() => {
      evaluateFlag("new-button", false);
    }, 1000);
    return () => clearInterval(interval);
  }, [autoTraffic, projectId, isNewButtonEnabled]);

  const isFetching = isFetchingFlags || isFetchingConfigs;

  if (!isClient) return null;

  return (
    <div className="max-w-6xl mx-auto pb-12 space-y-6" style={{ fontFamily: "var(--font-sans)" }}>
      {/* Header */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.4, ease: EASE_ENTER }}
        className="flex items-center justify-between flex-wrap gap-4"
      >
        <div>
          <h1 className="text-2xl font-bold text-[var(--text)] flex items-center gap-2">
            <PlayCircle className="w-6 h-6 text-[var(--link)]" />
            Live Application Demo
          </h1>
          <p className="text-sm text-[var(--muted)] mt-1">
            Connected live to <strong className="text-[var(--ink)] capitalize">{env}</strong>. Toggle flags below or on the Feature Flags page to watch the storefront morph in real time.
          </p>
        </div>

        <div className="flex items-center gap-3">
          {isFetching && <RefreshCcw className="w-4 h-4 text-[var(--muted)] animate-spin" />}
          <div className="px-3 py-1.5 rounded-full bg-[var(--success-soft)] text-[var(--success-deep)] border border-[var(--success-border)] text-xs font-medium flex items-center gap-2">
            <span className="relative flex h-2 w-2">
              <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-[var(--success)] opacity-75" />
              <span className="relative inline-flex rounded-full h-2 w-2 bg-[var(--success)]" />
            </span>
            Live Polling · {lastLatencyMs}
          </div>
        </div>
      </motion.div>

      {/* Animated Real-Time Evaluation Pipeline Strip */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, delay: 0.05, ease: EASE_ENTER }}
        className="rounded-xl border p-4 flex flex-col sm:flex-row items-center justify-between gap-4"
        style={{ background: "var(--code-bg)", borderColor: "var(--code-border)" }}
      >
        <div className="flex items-center gap-2.5 text-xs font-mono" style={{ color: "#38bdf8" }}>
          <Radio className="w-4 h-4" />
          <span>Storefront App</span>
        </div>

        <div className="flex-1 w-full sm:w-auto flex items-center gap-3">
          <div className="flex-1 h-4 relative flex items-center">
            <div className="w-full h-px bg-white/15" />
            <motion.span
              key={`p1-${pulseCount}`}
              className="absolute w-2.5 h-2.5 rounded-full bg-[#38bdf8]"
              initial={{ left: "0%", opacity: 1 }}
              animate={{ left: ["0%", "94%"], opacity: [0.3, 1, 0.2] }}
              transition={{ duration: autoTraffic ? 0.9 : 2.4, repeat: Infinity, ease: "linear" }}
            />
          </div>

          <div
            className="px-3 py-1.5 rounded-md border text-[11px] font-mono flex items-center gap-1.5 flex-shrink-0"
            style={{ background: "var(--code-surface)", borderColor: "rgba(56,189,248,0.3)", color: "#f8fafc" }}
          >
            <Server className="w-3.5 h-3.5 text-[#38bdf8]" />
            FlagFlow Engine
          </div>

          <div className="flex-1 h-4 relative flex items-center">
            <div className="w-full h-px bg-white/15" />
            <motion.span
              key={`p2-${pulseCount}`}
              className="absolute w-2.5 h-2.5 rounded-full"
              style={{ background: isNewButtonEnabled ? "#34d399" : "#fbbf24" }}
              initial={{ left: "0%", opacity: 1 }}
              animate={{ left: ["0%", "94%"], opacity: [0.3, 1, 0.2] }}
              transition={{ duration: autoTraffic ? 0.9 : 2.4, delay: 0.45, repeat: Infinity, ease: "linear" }}
            />
          </div>
        </div>

        <div className="flex items-center gap-2 text-xs font-mono flex-shrink-0">
          <span
            className="px-2.5 py-1 rounded-md border"
            style={{
              background: isNewButtonEnabled ? "rgba(34,197,94,0.14)" : "rgba(245,158,11,0.14)",
              borderColor: isNewButtonEnabled ? "rgba(34,197,94,0.35)" : "rgba(245,158,11,0.35)",
              color: isNewButtonEnabled ? "#34d399" : "#fbbf24",
            }}
          >
            new-button: {isNewButtonEnabled ? "ON" : "OFF"}
          </span>
        </div>
      </motion.div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-8">
        {/* Left Side - Live Flag Controls + Colourful Live JSON */}
        <div className="space-y-6">
          {/* Quick Live Controls */}
          <motion.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, delay: 0.08, ease: EASE_ENTER }}
            className="rounded-xl border border-[var(--border)] bg-[var(--card)] p-5 space-y-3"
            style={{ boxShadow: "var(--shadow-2)" }}
          >
            <div className="flex items-center justify-between">
              <h2 className="text-[15px] font-semibold text-[var(--text)]">Live Flag Controls ({env})</h2>
              <span className="text-[11px] font-mono text-[var(--mute)]">Click to toggle live</span>
            </div>

            {[
              { flag: newButtonFlag, key: "new-button", enabled: isNewButtonEnabled, desc: "Morphs checkout CTA into Express Purchase" },
              { flag: promoBannerFlag, key: "promo-banner", enabled: isPromoBannerEnabled, desc: "Animates promo banner & applies remote discount" },
            ].map((item) => (
              <div
                key={item.key}
                className="flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-lg border border-[var(--border)] bg-[var(--canvas-soft)]"
              >
                <div className="min-w-0">
                  <div className="text-[13px] font-mono font-medium text-[var(--ink)]">{item.key}</div>
                  <div className="text-[11.5px] text-[var(--mute)] truncate">{item.desc}</div>
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={item.enabled}
                  disabled={!item.flag || toggleFlagMutation.isPending}
                  onClick={() => item.flag && toggleFlagMutation.mutate({ flag: item.flag, enabled: !item.enabled })}
                  className="relative inline-flex h-5 w-9 items-center rounded-full transition-colors cursor-pointer px-0.5 flex-shrink-0 disabled:opacity-40"
                  style={{ background: item.enabled ? "var(--link)" : "var(--hairline-strong)" }}
                >
                  <motion.span
                    layout
                    transition={{ duration: 0.16, ease: [0.2, 0.8, 0.2, 1] }}
                    className="inline-block h-3.5 w-3.5 rounded-full bg-white shadow-sm"
                    style={{ marginLeft: item.enabled ? "auto" : 0 }}
                  />
                </button>
              </div>
            ))}
          </motion.div>

          {/* Colourful Live JSON Payload */}
          <motion.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, delay: 0.14, ease: EASE_ENTER }}
            className="rounded-xl border overflow-hidden"
            style={{ background: "var(--code-bg)", borderColor: "var(--code-border)", boxShadow: "var(--shadow-3)" }}
          >
            <div
              className="flex items-center justify-between px-4 py-2.5 border-b"
              style={{ background: "var(--code-surface)", borderColor: "var(--code-border)" }}
            >
              <h3 className="caption-mono" style={{ color: "var(--code-mute)" }}>
                Raw Evaluation Payload · JSON
              </h3>
              <div className="flex items-center gap-2">
                <AnimatePresence mode="popLayout">
                  {pulseCount > 0 && (
                    <motion.span
                      key={pulseCount}
                      initial={{ opacity: 0, y: 6, scale: 0.9 }}
                      animate={{ opacity: 1, y: 0, scale: 1 }}
                      exit={{ opacity: 0, y: -6 }}
                      className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-[#0070f3]/20 text-[#38bdf8]"
                    >
                      +1 eval
                    </motion.span>
                  )}
                </AnimatePresence>
                <span className="text-[11px] font-mono" style={{ color: "#34d399" }}>
                  LIVE
                </span>
              </div>
            </div>
            <pre className="p-4 text-[12px] leading-6 overflow-x-auto">
              <SyntaxHighlight
                language="json"
                showLineNumbers
                code={JSON.stringify(
                  {
                    environment: env,
                    flags: {
                      "new-button": {
                        enabled: isNewButtonEnabled,
                        evaluations: newButtonFlag?.evaluations || 0,
                      },
                      "promo-banner": {
                        enabled: isPromoBannerEnabled,
                        evaluations: promoBannerFlag?.evaluations || 0,
                      },
                    },
                    remoteConfig: {
                      max_login: maxLogins,
                      checkout_discount_pct: discountPct,
                    },
                  },
                  null,
                  2
                )}
              />
            </pre>
          </motion.div>
        </div>

        {/* Right Side - Animated Simulated Storefront Card */}
        <motion.div
          initial={{ opacity: 0, scale: 0.985 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ duration: 0.5, delay: 0.1, ease: EASE_ENTER }}
          className="rounded-xl border border-[var(--border)] bg-[var(--card)] overflow-hidden flex flex-col"
          style={{ boxShadow: "var(--shadow-4)" }}
        >
          {/* Browser Chrome */}
          <div className="h-10 bg-[var(--canvas-soft)] border-b border-[var(--border)] flex items-center px-4 gap-2">
            <div className="flex gap-1.5">
              <div className="w-2.5 h-2.5 rounded-full bg-[#ef4444]/80" />
              <div className="w-2.5 h-2.5 rounded-full bg-[#f59e0b]/80" />
              <div className="w-2.5 h-2.5 rounded-full bg-[#22c55e]/80" />
            </div>
            <div className="ml-3 flex-1 h-6 rounded bg-[var(--canvas)] border border-[var(--border)] flex items-center justify-center gap-2 text-[11px] text-[var(--muted)] font-mono">
              <span className="w-1.5 h-1.5 rounded-full bg-[var(--success)]" />
              store.flagflow.dev/checkout
            </div>
          </div>

          {/* Animated Promo Banner (Flag-driven) */}
          <AnimatePresence initial={false}>
            {isPromoBannerEnabled && (
              <motion.div
                initial={{ opacity: 0, y: -16 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -16 }}
                transition={{ duration: 0.28, ease: EASE_ENTER }}
                className="px-4 py-2.5 text-xs font-medium flex items-center justify-center gap-2 border-b"
                style={{
                  background: "var(--link-bg-soft)",
                  borderColor: "var(--link-border)",
                  color: "var(--link-deep)",
                }}
              >
                <Sparkles className="w-3.5 h-3.5 flex-shrink-0" />
                <span>{bannerText}</span>
              </motion.div>
            )}
          </AnimatePresence>

          {/* Storefront Body */}
          <div className="flex-1 p-7 flex flex-col items-center justify-center text-center relative">
            {/* Animated Cart Icon with Evaluation Pulse Ring */}
            <div className="relative mb-5">
              <AnimatePresence>
                {(pulseCount > 0 || autoTraffic) && (
                  <motion.span
                    key={`ring-${pulseCount}`}
                    initial={{ scale: 0.85, opacity: 0.65 }}
                    animate={{ scale: 1.55, opacity: 0 }}
                    transition={{ duration: 0.65, ease: "easeOut" }}
                    className="absolute inset-0 rounded-2xl border-2 border-[var(--link)] pointer-events-none"
                  />
                )}
              </AnimatePresence>
              <motion.div
                animate={{ y: [0, -3, 0] }}
                transition={{ duration: 3.2, repeat: Infinity, ease: "easeInOut" }}
                className="w-14 h-14 rounded-2xl bg-[var(--canvas-soft-2)] border border-[var(--border)] flex items-center justify-center relative z-10"
              >
                <ShoppingCart className="w-6 h-6 text-[var(--ink)]" strokeWidth={1.6} />
              </motion.div>
            </div>

            <h2 className="text-xl font-bold text-[var(--text)] mb-1">Checkout</h2>
            <p className="text-[var(--muted)] text-sm max-w-[260px] mb-5">
              You are about to purchase the Pro Workspace Subscription.
            </p>

            {/* Animated Order Summary Box */}
            <motion.div
              layout
              className="w-full max-w-[290px] p-4 rounded-xl border border-[var(--border)] bg-[var(--canvas-soft)] mb-5 space-y-2.5"
            >
              <div className="flex justify-between text-sm">
                <span className="text-[var(--muted)]">Subtotal</span>
                <span className="text-[var(--text)] font-mono font-medium">${subtotal.toFixed(2)}</span>
              </div>

              <AnimatePresence>
                {discountVal > 0 && (
                  <motion.div
                    initial={{ opacity: 0, y: -6 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0, y: -6 }}
                    className="flex justify-between text-sm text-[var(--success-deep)]"
                  >
                    <span className="inline-flex items-center gap-1">
                      <Tag className="w-3 h-3" /> Promo ({discountPct}%)
                    </span>
                    <span className="font-mono font-medium">-${discountVal.toFixed(2)}</span>
                  </motion.div>
                )}
              </AnimatePresence>

              <div className="flex justify-between text-sm">
                <span className="text-[var(--muted)]">Tax</span>
                <span className="text-[var(--text)] font-mono font-medium">$0.00</span>
              </div>
              <div className="h-px w-full bg-[var(--border)]" />
              <div className="flex justify-between font-bold text-sm">
                <span className="text-[var(--text)]">Total</span>
                <motion.span
                  key={total}
                  initial={{ scale: 0.9, opacity: 0.5 }}
                  animate={{ scale: 1, opacity: 1 }}
                  className="text-[var(--link)] font-mono"
                >
                  ${total.toFixed(2)}
                </motion.span>
              </div>
            </motion.div>

            {/* Auto Traffic Toggle */}
            <div className="mb-4 w-full max-w-[290px] flex items-center justify-between px-3.5 py-2.5 rounded-lg border border-[var(--border)] bg-[var(--canvas-soft)]">
              <div className="flex items-center gap-2 text-[13px] text-[var(--body)]">
                <Zap className={`w-4 h-4 transition-colors ${autoTraffic ? "text-[var(--warning)]" : "text-[var(--mute)]"}`} />
                Simulate Auto Traffic
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={autoTraffic}
                onClick={() => setAutoTraffic(!autoTraffic)}
                className="relative inline-flex h-5 w-9 items-center rounded-full transition-colors cursor-pointer px-0.5"
                style={{ background: autoTraffic ? "var(--success)" : "var(--hairline-strong)" }}
              >
                <motion.span
                  layout
                  transition={{ duration: 0.16, ease: [0.2, 0.8, 0.2, 1] }}
                  className="inline-block h-3.5 w-3.5 rounded-full bg-white shadow-sm"
                  style={{ marginLeft: autoTraffic ? "auto" : 0 }}
                />
              </button>
            </div>

            {/* Feature-Flagged Morphing Checkout Button */}
            <div className="w-full max-w-[290px]">
              <AnimatePresence mode="wait">
                {isNewButtonEnabled ? (
                  <motion.button
                    key="btn-enabled"
                    initial={{ opacity: 0, y: 6, scale: 0.97 }}
                    animate={{ opacity: 1, y: 0, scale: 1 }}
                    exit={{ opacity: 0, y: -6, scale: 0.97 }}
                    transition={{ duration: 0.22, ease: EASE_ENTER }}
                    whileHover={{ y: -1 }}
                    whileTap={{ scale: 0.985 }}
                    onClick={() => evaluateFlag("new-button", true)}
                    className="w-full py-3 rounded-lg bg-[var(--link)] hover:opacity-95 text-white font-semibold text-sm transition-opacity cursor-pointer shadow-md"
                  >
                    Complete Purchase Now · ${total.toFixed(2)} →
                  </motion.button>
                ) : (
                  <motion.button
                    key="btn-disabled"
                    initial={{ opacity: 0, y: 6, scale: 0.97 }}
                    animate={{ opacity: 1, y: 0, scale: 1 }}
                    exit={{ opacity: 0, y: -6, scale: 0.97 }}
                    transition={{ duration: 0.22, ease: EASE_ENTER }}
                    whileHover={{ y: -1 }}
                    whileTap={{ scale: 0.985 }}
                    onClick={() => evaluateFlag("new-button", true)}
                    className="w-full py-2.5 border border-[var(--hairline-strong)] text-[var(--body)] font-semibold text-sm hover:bg-[var(--canvas-soft-2)] transition-colors rounded-lg cursor-pointer"
                  >
                    Submit Order
                  </motion.button>
                )}
              </AnimatePresence>
            </div>

            {/* Live Simulated Incoming Evaluations Feed */}
            <div className="w-full max-w-[290px] mt-4 min-h-[44px] space-y-1.5">
              <AnimatePresence initial={false}>
                {lastOrderMsg ? (
                  <motion.div
                    key="order-msg"
                    initial={{ opacity: 0, y: 6 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0, y: -4 }}
                    className="inline-flex items-center gap-1.5 text-xs font-medium text-[var(--success-deep)] bg-[var(--success-soft)] border border-[var(--success-border)] px-3 py-1.5 rounded-full"
                  >
                    <CheckCircle2 className="w-3.5 h-3.5 flex-shrink-0" />
                    {lastOrderMsg}
                  </motion.div>
                ) : (
                  trafficEvents.slice(0, 2).map((ev) => (
                    <motion.div
                      key={ev.id}
                      initial={{ opacity: 0, y: -8 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={{ opacity: 0 }}
                      transition={{ duration: 0.2 }}
                      className="flex items-center justify-between px-2.5 py-1 rounded bg-[var(--canvas-soft)] border border-[var(--hairline)] text-[10.5px] font-mono"
                    >
                      <span className="text-[var(--mute)]">{ev.user}</span>
                      <span className="text-[var(--ink)]">{ev.flag}</span>
                      <span className={ev.result ? "text-[var(--success-deep)]" : "text-[var(--mute)]"}>
                        {ev.result ? "true" : "false"} · {ev.ms}
                      </span>
                    </motion.div>
                  ))
                )}
              </AnimatePresence>
            </div>

            <p className="text-[11px] text-[var(--muted)] mt-3 font-mono">
              Remote Config · max_login = {maxLogins} · discount = {discountPct}%
            </p>
          </div>
        </motion.div>
      </div>
    </div>
  );
}
