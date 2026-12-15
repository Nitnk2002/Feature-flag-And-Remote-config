"use client";
import { useState, useEffect } from "react";
import Link from "next/link";
import { motion, AnimatePresence } from "framer-motion";
import { ArrowRight, Check, Copy, ExternalLink, PlayCircle, X, BookOpen } from "lucide-react";
import { ThemeToggle } from "@/components/ThemeToggle";
import { SyntaxHighlight } from "@/components/shared/SyntaxHighlight";
import {
  AnimatedCounter,
  EvaluationPipelineDiagram,
  WordHighlightMoment,
} from "@/components/landing/TasteMoments";
import { getAuthUser } from "@/lib/api";

const EASE_ENTER = [0.22, 1, 0.36, 1] as const;

// ─── Data ──────────────────────────────────────────────────────────────────────

const features = [
  {
    accent: "#0070f3",
    eyebrow: "Instant propagation",
    title: "Sub-2ms flag evaluation.",
    desc: "Flag configurations are cached per environment in Redis with automatic invalidation on every update.",
  },
  {
    accent: "#0f9d58",
    eyebrow: "Deterministic rollouts",
    title: "Deploy 1% → 100% safely.",
    desc: "Consistent SHA-256 user bucketing guarantees stable assignment across sessions, with a one-click kill switch.",
  },
  {
    accent: "#d97706",
    eyebrow: "Attribute targeting",
    title: "Target exact user cohorts.",
    desc: "Evaluate targeted user IDs and attribute rules (EQUALS, IN, EXISTS, ALL/ANY) before falling back to rollout.",
  },
];

const sdkCode: Record<string, { lang: string; code: string }> = {
  JavaScript: {
    lang: "javascript",
    code: `// Evaluate a feature flag with user targeting attributes
const res = await fetch('http://localhost:8080/api/client/flags/new-checkout/evaluate', {
  method: 'POST',
  headers: {
    'X-API-KEY': 'ff_prod_xxxxxxxxxxxx',
    'Content-Type': 'application/json',
  },
  body: JSON.stringify({
    userId: 'user_42',
    attributes: { plan: 'pro', country: 'IN' },
  }),
});

const { enabled, reason } = await res.json();
if (enabled) renderNewCheckout();`,
  },
  Python: {
    lang: "python",
    code: `# Evaluate a feature flag via FlagFlow REST SDK endpoint
import requests

res = requests.post(
    "http://localhost:8080/api/client/flags/new-checkout/evaluate",
    headers={"X-API-KEY": "ff_prod_xxxxxxxxxxxx"},
    json={"userId": "user_42", "attributes": {"plan": "pro"}},
    timeout=2,
)

if res.json().get("enabled"):
    render_new_checkout()`,
  },
  Go: {
    lang: "go",
    code: `// Deterministic evaluation from a Go backend service
req, _ := http.NewRequest("POST",
    "http://localhost:8080/api/client/flags/new-checkout/evaluate",
    bytes.NewBufferString(\`{"userId":"user_42"}\`),
)
req.Header.Set("X-API-KEY", "ff_prod_xxxxxxxxxxxx")
req.Header.Set("Content-Type", "application/json")

resp, _ := http.DefaultClient.Do(req)`,
  },
  Java: {
    lang: "java",
    code: `// Spring Boot / Java 17 SDK evaluation request
HttpRequest request = HttpRequest.newBuilder()
    .uri(URI.create("http://localhost:8080/api/client/flags/new-checkout/evaluate"))
    .header("X-API-KEY", "ff_prod_xxxxxxxxxxxx")
    .header("Content-Type", "application/json")
    .POST(HttpRequest.BodyPublishers.ofString("{\\"userId\\":\\"user_42\\"}"))
    .build();`,
  },
  cURL: {
    lang: "bash",
    code: `# Test flag evaluation directly from your terminal
curl -X POST "http://localhost:8080/api/client/flags/new-checkout/evaluate" \\
  -H "X-API-KEY: ff_prod_xxxxxxxxxxxx" \\
  -H "Content-Type: application/json" \\
  -d '{"userId":"user_42","attributes":{"plan":"pro"}}'`,
  },
};

const blogPosts = [
  {
    id: "deterministic-rollouts",
    date: "Engineering · 4 min read",
    title: "Why we use SHA-256 bucketing for percentage rollouts",
    summary: "How deterministic hashing keeps every user in the exact same cohort as you ramp from 5% to 50% to 100%.",
    codeLang: "java",
    code: `// Deterministic bucket in [0, 99] from (flagKey + ":" + userId)
int bucket = Math.floorMod(sha256Int(flagKey + ":" + userId), 100);
boolean enabled = bucket < rolloutPercentage;`,
    body: "Random number rollouts cause users to flicker between experiences on every page refresh. FlagFlow hashes the flag key together with the user ID using SHA-256 and maps the digest into a stable 0–99 bucket. Raising rollout from 10% to 25% strictly expands the cohort without ever kicking out existing users.",
  },
  {
    id: "hashed-api-keys",
    date: "Security · 3 min read",
    title: "Zero-plaintext API keys with SHA-256 and instant rotation",
    summary: "Protecting SDK credentials in MongoDB and Redis by storing only key hashes and 12-character previews.",
    codeLang: "bash",
    code: `# Rotate an API key with zero downtime
curl -X POST "http://localhost:8080/api/projects/{projectId}/api-keys/{id}/rotate" \\
  -H "Authorization: Bearer YOUR_JWT"`,
    body: "Raw SDK API keys are shown exactly once at creation time. FlagFlow stores only the SHA-256 hash and a 12-character display prefix in MongoDB, and caches non-secret metadata in Redis keyed by hash. Even a database snapshot never exposes usable credentials.",
  },
  {
    id: "redis-lua-analytics",
    date: "Architecture · 5 min read",
    title: "Atomic Redis Lua scripts for rate limiting & analytics",
    summary: "Enforcing per-key request budgets and tracking daily evaluations in a single round-trip with fail-open safety.",
    codeLang: "javascript",
    code: `// Response headers returned on every SDK evaluation
X-RateLimit-Limit: 120
X-RateLimit-Remaining: 118
X-RateLimit-Reset: 1732800060`,
    body: "Instead of multi-command race conditions, FlagFlow executes atomic Redis Lua scripts to increment fixed-window counters and daily evaluation metrics in one network hop. If Redis is temporarily unreachable, the rate limiter fails open so your production traffic never stalls.",
  },
];

const pricing = [
  {
    name: "Hobby",
    price: "Free",
    desc: "For personal projects and experiments.",
    features: ["Up to 5 feature flags", "1 project, 3 environments", "10k evaluations/month", "1 team member", "7-day audit log"],
    cta: "Start free",
    featured: false,
  },
  {
    name: "Pro",
    price: "$49",
    period: "/mo",
    desc: "For growing engineering teams.",
    features: ["Unlimited feature flags", "5 projects, all environments", "10M evaluations/month", "10 team members", "Targeting rules + segments", "90-day audit log", "API key rotation"],
    cta: "Start free trial",
    featured: true,
  },
  {
    name: "Enterprise",
    price: "Custom",
    desc: "For large-scale deployments.",
    features: ["Unlimited everything", "SSO / SAML / SCIM", "RBAC + permissions", "Self-hosted Docker / K8s", "99.99% SLA guarantee", "Dedicated support", "2-year audit log"],
    cta: "Contact sales",
    featured: false,
  },
];

const faqs = [
  { q: "How quickly do flag changes propagate?", a: "Flag mutations immediately evict the per-environment Redis cache key, so subsequent SDK evaluations pick up the new value in milliseconds." },
  { q: "Is there a free tier?", a: "Yes. The Hobby tier is completely free with up to 5 flags, 1 project, and 10k evaluations per month — no credit card required." },
  { q: "Which languages and SDKs are supported?", a: "Any stack that speaks HTTP/JSON works out of the box, with copy-ready JavaScript/TypeScript, Python, Go, Java, and cURL examples." },
  { q: "Can I self-host FlagFlow?", a: "Yes. FlagFlow runs on standard Java 17 + Spring Boot, MongoDB 7, and Redis 7 with a ready-to-run Docker Compose setup." },
  { q: "How does percentage rollout work?", a: "FlagFlow uses a deterministic SHA-256 hash of the flag key and user ID, ensuring the same user always lands in the same rollout bucket." },
];

const logos = ["Stripe", "Notion", "Shopify", "Vercel", "Linear", "Figma"];

// ─── Component ─────────────────────────────────────────────────────────────────

export default function LandingPage() {
  const [activeSdk, setActiveSdk] = useState("JavaScript");
  const [copiedSdk, setCopiedSdk] = useState(false);
  const [activePost, setActivePost] = useState<(typeof blogPosts)[number] | null>(null);
  const [authUser, setAuthUser] = useState<any>(null);

  // Interactive Hero + Live Demo Playground state
  const [demoEnv, setDemoEnv] = useState<"development" | "staging" | "production">("production");
  const [demoRollout, setDemoRollout] = useState(65);
  const [demoFlags, setDemoFlags] = useState({
    "new-checkout-flow": true,
    "ai-search-v2": false,
    "dark-mode-beta": true,
  });

  useEffect(() => {
    setAuthUser(getAuthUser());
  }, []);

  const toggleDemoFlag = (key: keyof typeof demoFlags) => {
    setDemoFlags((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const handleCopySdk = async () => {
    await navigator.clipboard.writeText(sdkCode[activeSdk].code);
    setCopiedSdk(true);
    setTimeout(() => setCopiedSdk(false), 1800);
  };

  const fullAppDemoHref = authUser?.orgSlug && authUser?.projectSlug
    ? `/app/${authUser.orgSlug}/${authUser.projectSlug}/demo`
    : "/login";

  const fullAppDocsHref = authUser?.orgSlug && authUser?.projectSlug
    ? `/app/${authUser.orgSlug}/${authUser.projectSlug}/docs`
    : "/login";

  const liveDemoPayload = JSON.stringify(
    {
      environment: demoEnv,
      userId: "user_42",
      rolloutPercentage: demoRollout,
      flags: {
        "new-checkout-flow": {
          enabled: demoFlags["new-checkout-flow"],
          reason: demoFlags["new-checkout-flow"] ? "ROLLOUT_MATCH" : "FLAG_DISABLED",
        },
        "ai-search-v2": {
          enabled: demoFlags["ai-search-v2"],
          reason: demoFlags["ai-search-v2"] ? "RULE_MATCH" : "FLAG_DISABLED",
        },
        "dark-mode-beta": {
          enabled: demoFlags["dark-mode-beta"],
          reason: demoFlags["dark-mode-beta"] ? "TARGETED_USER" : "FLAG_DISABLED",
        },
      },
    },
    null,
    2
  );

  return (
    <div className="min-h-screen" style={{ background: "var(--canvas-soft)", color: "var(--ink)", fontFamily: "var(--font-sans)" }}>

      {/* ── NAV ── */}
      <nav
        className="fixed top-0 left-0 right-0 z-50 flex items-center justify-between px-6 border-b"
        style={{
          height: 64,
          background: "var(--nav-bg)",
          borderColor: "var(--hairline)",
          backdropFilter: "blur(12px)",
        }}
      >
        <a href="#top" className="flex items-center gap-2 no-underline">
          <div
            className="w-7 h-7 rounded-[6px] flex items-center justify-center flex-shrink-0"
            style={{ background: "var(--ink)" }}
          >
            <svg width="12" height="12" viewBox="0 0 14 14" fill="none">
              <path d="M7 1L13 12H1L7 1Z" fill="var(--on-primary)" />
            </svg>
          </div>
          <span className="font-semibold text-[15px]" style={{ color: "var(--ink)", letterSpacing: "-0.02em" }}>
            FlagFlow
          </span>
        </a>

        <div className="hidden md:flex items-center gap-2">
          {[
            { label: "Features", href: "#features" },
            { label: "Live Demo", href: "#demo" },
            { label: "Docs", href: "#docs" },
            { label: "Pricing", href: "#pricing" },
            { label: "Blog", href: "#blog" },
          ].map((item) => (
            <a
              key={item.label}
              href={item.href}
              className="m-nav-link px-2.5 h-8 text-[13px] font-medium"
            >
              {item.label}
            </a>
          ))}
        </div>

        <div className="flex items-center gap-2">
          <ThemeToggle />
          <Link href="/login">
            <button className="btn-secondary-sm">Sign in</button>
          </Link>
          <Link href="/register">
            <button className="btn-primary-sm">Sign up</button>
          </Link>
        </div>
      </nav>

      {/* ── HERO ── */}
      <section
        id="top"
        className="mesh-gradient pt-36 pb-24 px-6 relative overflow-hidden"
        style={{ backgroundColor: "var(--canvas-soft)" }}
      >
        <div className="max-w-4xl mx-auto text-center relative z-10">
          {/* Eyebrow */}
          <motion.div
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, ease: EASE_ENTER }}
            className="inline-flex items-center gap-2 px-3 py-1 rounded-full border text-[12px] mb-7"
            style={{ background: "var(--canvas)", borderColor: "var(--hairline)", color: "var(--body)", fontFamily: "var(--font-mono)" }}
          >
            <span className="w-1.5 h-1.5 rounded-full bg-[var(--success)]" />
            Sub-2ms Redis evaluation · SHA-256 deterministic rollouts
          </motion.div>

          {/* Headline — Line-by-line word-mask entrance (taste-skill motion.md) */}
          <h1 className="display-xl mb-5" style={{ color: "var(--ink)" }}>
            <span className="block overflow-hidden pb-1">
              <motion.span
                className="block"
                initial={{ y: "100%" }}
                animate={{ y: "0%" }}
                transition={{ duration: 0.7, ease: EASE_ENTER }}
              >
                Ship fearlessly.
              </motion.span>
            </span>
            <span className="block overflow-hidden pb-1">
              <motion.span
                className="block"
                style={{ color: "var(--link)" }}
                initial={{ y: "100%" }}
                animate={{ y: "0%" }}
                transition={{ duration: 0.7, delay: 0.08, ease: EASE_ENTER }}
              >
                Control everything.
              </motion.span>
            </span>
          </h1>

          <motion.p
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.52, delay: 0.28, ease: EASE_ENTER }}
            className="body-lg mb-8 mx-auto"
            style={{ color: "var(--body)", maxWidth: 540 }}
          >
            Feature flags and remote config for engineering teams. Deploy any time, target cohorts safely, and roll back in milliseconds.
          </motion.p>

          {/* CTAs */}
          <motion.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.52, delay: 0.34, ease: EASE_ENTER }}
            className="flex items-center justify-center gap-3 flex-wrap"
          >
            <Link href="/register">
              <button className="btn-primary h-11 px-5 text-[15px] group">
                Start for free
                <ArrowRight className="w-4 h-4 transition-transform group-hover:translate-x-[3px]" strokeWidth={1.75} />
              </button>
            </Link>
            <a href="#demo" className="no-underline">
              <button className="btn-secondary h-11 px-5 text-[15px]">
                <PlayCircle className="w-4 h-4" strokeWidth={1.75} />
                View live demo
              </button>
            </a>
          </motion.div>
        </div>

        {/* Interactive Hero Dashboard Preview */}
        <motion.div
          initial={{ opacity: 0, scale: 0.98 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ duration: 0.75, delay: 0.26, ease: EASE_ENTER }}
          className="max-w-4xl mx-auto mt-14 rounded-xl overflow-hidden"
          style={{ boxShadow: "var(--shadow-5)", border: "1px solid var(--hairline)" }}
        >
          <div className="flex flex-col sm:flex-row" style={{ background: "var(--canvas)", minHeight: 240 }}>
            {/* Sidebar */}
            <div className="sm:w-44 border-b sm:border-b-0 sm:border-r flex sm:flex-col p-3 gap-1" style={{ borderColor: "var(--hairline)", background: "var(--canvas)" }}>
              <div className="flex items-center gap-2 px-2 py-2 sm:mb-1">
                <div className="w-5 h-5 rounded-[4px] flex items-center justify-center" style={{ background: "var(--ink)" }}>
                  <svg width="10" height="10" viewBox="0 0 14 14" fill="none">
                    <path d="M7 1L13 12H1L7 1Z" fill="var(--on-primary)" />
                  </svg>
                </div>
                <span className="text-[12px] font-semibold" style={{ color: "var(--ink)" }}>FlagFlow</span>
              </div>
              {["Dashboard", "Feature Flags", "Analytics", "API Keys"].map((item, i) => (
                <div
                  key={item}
                  className="hidden sm:flex items-center gap-2 px-2 py-1.5 rounded text-[11px]"
                  style={{
                    background: i === 1 ? "var(--canvas-soft-2)" : "transparent",
                    color: i === 1 ? "var(--ink)" : "var(--mute)",
                    fontWeight: i === 1 ? 500 : 400,
                    position: "relative",
                  }}
                >
                  {i === 1 && (
                    <div
                      style={{
                        position: "absolute",
                        left: 0,
                        top: "50%",
                        transform: "translateY(-50%)",
                        width: 2,
                        height: 12,
                        background: "var(--link)",
                        borderRadius: "0 2px 2px 0",
                      }}
                    />
                  )}
                  <div className="w-2 h-2 rounded-sm" style={{ background: i === 1 ? "var(--link)" : "var(--hairline-strong)" }} />
                  {item}
                </div>
              ))}
            </div>
            {/* Interactive Content */}
            <div className="flex-1 p-4" style={{ background: "var(--canvas-soft)" }}>
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-2 mb-3">
                <div className="rounded-lg p-2.5 text-left" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-1)" }}>
                  <div className="text-[14px] font-semibold font-mono" style={{ color: "var(--ink)" }}>
                    <AnimatedCounter target={24} />
                  </div>
                  <div className="text-[10px]" style={{ color: "var(--mute)" }}>Flags</div>
                </div>
                <div className="rounded-lg p-2.5 text-left" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-1)" }}>
                  <div className="text-[14px] font-semibold font-mono" style={{ color: "var(--ink)" }}>
                    {Object.values(demoFlags).filter(Boolean).length}
                  </div>
                  <div className="text-[10px]" style={{ color: "var(--mute)" }}>Live On</div>
                </div>
                <div className="rounded-lg p-2.5 text-left" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-1)" }}>
                  <div className="text-[14px] font-semibold font-mono" style={{ color: "var(--ink)" }}>
                    {demoRollout}%
                  </div>
                  <div className="text-[10px]" style={{ color: "var(--mute)" }}>Rollout</div>
                </div>
                <div className="rounded-lg p-2.5 text-left" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-1)" }}>
                  <div className="text-[14px] font-semibold font-mono" style={{ color: "var(--ink)" }}>
                    <AnimatedCounter target={1.4} decimals={1} suffix="ms" />
                  </div>
                  <div className="text-[10px]" style={{ color: "var(--mute)" }}>Latency</div>
                </div>
              </div>
              <div className="rounded-lg overflow-hidden" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)" }}>
                {(Object.keys(demoFlags) as Array<keyof typeof demoFlags>).map((key, i) => {
                  const on = demoFlags[key];
                  return (
                    <div
                      key={key}
                      className="flex items-center gap-3 px-3 py-2.5"
                      style={{ borderBottom: i < 2 ? "1px solid var(--hairline)" : "none" }}
                    >
                      <span className="text-[12px] font-mono flex-1 text-left" style={{ color: "var(--ink)" }}>{key}</span>
                      <span
                        className="text-[10px] font-mono px-1.5 py-0.5 rounded"
                        style={{
                          background: on ? "var(--success-soft)" : "var(--canvas-soft-2)",
                          color: on ? "var(--success-deep)" : "var(--mute)",
                        }}
                      >
                        {on ? "ENABLED" : "OFF"}
                      </span>
                      <button
                        type="button"
                        role="switch"
                        aria-checked={on}
                        aria-label={`Toggle ${key}`}
                        onClick={() => toggleDemoFlag(key)}
                        className="w-8 h-4 rounded-full flex items-center px-0.5 transition-colors cursor-pointer"
                        style={{ background: on ? "var(--link)" : "var(--hairline-strong)" }}
                      >
                        <motion.div
                          layout
                          transition={{ duration: 0.16, ease: [0.2, 0.8, 0.2, 1] }}
                          className="w-3 h-3 rounded-full bg-white shadow-sm"
                          style={{ marginLeft: on ? "auto" : 0 }}
                        />
                      </button>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        </motion.div>
      </section>

      {/* ── LOGO STRIP ── */}
      <section className="py-10 px-6 border-y" style={{ background: "var(--canvas)", borderColor: "var(--hairline)" }}>
        <div className="max-w-4xl mx-auto">
          <p className="text-center text-[11px] mb-6" style={{ color: "var(--mute)", fontFamily: "var(--font-mono)", letterSpacing: "0.08em", textTransform: "uppercase" }}>
            Built with patterns trusted by modern engineering teams
          </p>
          <div className="flex items-center justify-center gap-8 flex-wrap">
            {logos.map((logo) => (
              <span key={logo} className="text-[13px] font-semibold" style={{ color: "var(--hairline-strong)", letterSpacing: "-0.02em" }}>
                {logo}
              </span>
            ))}
          </div>
        </div>
      </section>

      {/* ── TASTE-SKILL MOMENT 1: SCROLL WORD-HIGHLIGHT STATEMENT ── */}
      <WordHighlightMoment />

      {/* ── FEATURES ── */}
      <section id="features" className="py-24 px-6" style={{ background: "var(--canvas-soft)" }}>
        <div className="max-w-5xl mx-auto">
          <div className="text-center mb-12">
            <p className="caption-mono mb-3" style={{ color: "var(--mute)" }}>Platform</p>
            <h2 className="display-lg mb-4" style={{ color: "var(--ink)" }}>Everything you need to ship safely.</h2>
            <p className="body-lg" style={{ color: "var(--body)", maxWidth: 480, margin: "0 auto" }}>
              From feature flags to remote config — one unified platform.
            </p>
          </div>

          {/* ── TASTE-SKILL MOMENT 2: LIVE ARCHITECTURE PIPELINE DIAGRAM ── */}
          <EvaluationPipelineDiagram />

          <div className="grid md:grid-cols-3 gap-5">
            {features.map((f) => (
              <div
                key={f.title}
                className="card transition-transform duration-150 hover:-translate-y-0.5"
              >
                <div
                  className="w-8 h-8 rounded-md mb-4 flex items-center justify-center"
                  style={{ background: f.accent }}
                >
                  <span className="w-2.5 h-2.5 rounded-full bg-white" />
                </div>
                <p className="caption-mono mb-2" style={{ color: "var(--mute)" }}>{f.eyebrow}</p>
                <h3 className="display-sm mb-2" style={{ color: "var(--ink)" }}>{f.title}</h3>
                <p className="body-sm" style={{ color: "var(--body)", lineHeight: 1.65 }}>{f.desc}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ── INTERACTIVE LIVE DEMO PLAYGROUND (#demo) ── */}
      <section id="demo" className="py-24 px-6 border-t" style={{ background: "var(--canvas)", borderColor: "var(--hairline)" }}>
        <div className="max-w-5xl mx-auto">
          <div className="flex flex-col md:flex-row md:items-end justify-between gap-4 mb-10">
            <div>
              <p className="caption-mono mb-2" style={{ color: "var(--link)" }}>Interactive Playground</p>
              <h2 className="display-lg" style={{ color: "var(--ink)" }}>Try FlagFlow live right here.</h2>
              <p className="body-md mt-2" style={{ color: "var(--body)", maxWidth: 520 }}>
                Toggle flags, switch environments, or drag the rollout slider to inspect the real-time evaluation response.
              </p>
            </div>
            <Link href={fullAppDemoHref}>
              <button className="btn-primary h-10 px-4 text-[14px] group">
                Open full workspace demo
                <ArrowRight className="w-4 h-4 transition-transform group-hover:translate-x-[3px]" strokeWidth={1.75} />
              </button>
            </Link>
          </div>

          <div className="grid lg:grid-cols-2 gap-6 items-stretch">
            {/* Left controls */}
            <div className="card flex flex-col justify-between gap-6">
              <div className="space-y-5">
                <div className="flex items-center justify-between">
                  <span className="text-[13px] font-semibold" style={{ color: "var(--ink)" }}>Environment</span>
                  <div className="flex items-center gap-1 p-1 rounded-md border" style={{ borderColor: "var(--hairline)", background: "var(--canvas-soft)" }}>
                    {(["development", "staging", "production"] as const).map((env) => (
                      <button
                        key={env}
                        type="button"
                        onClick={() => setDemoEnv(env)}
                        className="px-2.5 py-1 rounded text-[12px] font-medium capitalize transition-colors cursor-pointer"
                        style={{
                          background: demoEnv === env ? "var(--canvas)" : "transparent",
                          color: demoEnv === env ? "var(--ink)" : "var(--mute)",
                          boxShadow: demoEnv === env ? "var(--shadow-1)" : "none",
                        }}
                      >
                        {env}
                      </button>
                    ))}
                  </div>
                </div>

                {/* Rollout Slider */}
                <div>
                  <div className="flex items-center justify-between mb-2">
                    <span className="text-[13px] font-medium" style={{ color: "var(--ink)" }}>Canary Rollout Percentage</span>
                    <span className="text-[13px] font-mono font-semibold" style={{ color: "var(--link)" }}>{demoRollout}%</span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={100}
                    value={demoRollout}
                    onChange={(e) => setDemoRollout(Number(e.target.value))}
                    aria-label="Canary rollout percentage"
                    className="w-full accent-[var(--link)] cursor-pointer"
                  />
                </div>

                {/* Interactive switches */}
                <div className="rounded-lg border divide-y" style={{ borderColor: "var(--hairline)" }}>
                  {(Object.keys(demoFlags) as Array<keyof typeof demoFlags>).map((key) => {
                    const on = demoFlags[key];
                    return (
                      <div key={key} className="flex items-center justify-between px-4 py-3" style={{ borderColor: "var(--hairline)" }}>
                        <span className="text-[13px] font-mono" style={{ color: "var(--ink)" }}>{key}</span>
                        <button
                          type="button"
                          role="switch"
                          aria-checked={on}
                          onClick={() => toggleDemoFlag(key)}
                          className="w-10 h-5 rounded-full flex items-center px-0.5 transition-colors cursor-pointer"
                          style={{ background: on ? "var(--link)" : "var(--hairline-strong)" }}
                        >
                          <motion.div
                            layout
                            transition={{ duration: 0.16, ease: [0.2, 0.8, 0.2, 1] }}
                            className="w-4 h-4 rounded-full bg-white shadow-sm"
                            style={{ marginLeft: on ? "auto" : 0 }}
                          />
                        </button>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Simulated checkout preview reacting to flag */}
              <div className="p-4 rounded-lg border flex items-center justify-between gap-4" style={{ background: "var(--canvas-soft)", borderColor: "var(--hairline)" }}>
                <div>
                  <div className="text-[12px] font-mono" style={{ color: "var(--mute)" }}>LIVE APP PREVIEW</div>
                  <div className="text-[14px] font-medium mt-0.5" style={{ color: "var(--ink)" }}>
                    {demoFlags["new-checkout-flow"] ? "New Express Checkout Active" : "Legacy Checkout Active"}
                  </div>
                </div>
                <span
                  className="px-3 py-1.5 rounded-md text-[12px] font-semibold transition-colors"
                  style={
                    demoFlags["new-checkout-flow"]
                      ? { background: "var(--link)", color: "#ffffff" }
                      : { background: "var(--canvas-soft-2)", color: "var(--mute)", border: "1px solid var(--hairline)" }
                  }
                >
                  {demoFlags["new-checkout-flow"] ? "Express Pay →" : "Standard Order"}
                </span>
              </div>
            </div>

            {/* Right: Colourful Live JSON Payload */}
            <div
              className="rounded-xl overflow-hidden border flex flex-col"
              style={{ background: "var(--code-bg)", borderColor: "var(--code-border)" }}
            >
              <div
                className="flex items-center justify-between px-4 py-2.5 border-b"
                style={{ background: "var(--code-surface)", borderColor: "var(--code-border)" }}
              >
                <div className="flex items-center gap-2">
                  <span className="w-2 h-2 rounded-full bg-[#34d399]" />
                  <span className="caption-mono" style={{ color: "var(--code-mute)" }}>
                    POST /api/client/flags/evaluate · 200 OK
                  </span>
                </div>
                <span className="text-[11px] font-mono" style={{ color: "#34d399" }}>1.4ms</span>
              </div>
              <pre className="p-5 text-[13px] leading-6 overflow-x-auto flex-1">
                <SyntaxHighlight code={liveDemoPayload} language="json" showLineNumbers />
              </pre>
            </div>
          </div>
        </div>
      </section>

      {/* ── SDK DOCS & CODE SHOWCASE (#docs) ── */}
      <section id="docs" className="py-24 px-6 border-y" style={{ background: "var(--code-bg)", borderColor: "var(--code-border)" }}>
        <div className="max-w-5xl mx-auto">
          <div className="flex flex-col md:flex-row md:items-end justify-between gap-4 mb-10">
            <div>
              <p className="caption-mono mb-3" style={{ color: "#38bdf8" }}>Developer Docs</p>
              <h2 className="display-lg mb-3" style={{ color: "#ffffff" }}>Integrate in any stack in minutes.</h2>
              <p className="body-lg" style={{ color: "rgba(255,255,255,0.65)", maxWidth: 520 }}>
                Authenticate with scoped SHA-256 API keys and evaluate flags over standard REST or OpenAPI 3.
              </p>
            </div>
            <div className="flex items-center gap-2.5 flex-wrap">
              <a
                href="http://localhost:8080/swagger-ui.html"
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center gap-1.5 h-9 px-3.5 rounded-md text-[13px] font-medium border transition-colors no-underline"
                style={{ borderColor: "rgba(255,255,255,0.2)", color: "#f3f4f6" }}
              >
                OpenAPI Swagger <ExternalLink className="w-3.5 h-3.5" />
              </a>
              <Link
                href={fullAppDocsHref}
                className="inline-flex items-center gap-1.5 h-9 px-3.5 rounded-md text-[13px] font-medium transition-opacity hover:opacity-90 no-underline"
                style={{ background: "#0070f3", color: "#ffffff" }}
              >
                <BookOpen className="w-3.5 h-3.5" /> Full SDK Guide
              </Link>
            </div>
          </div>

          <div className="rounded-xl overflow-hidden border" style={{ borderColor: "var(--code-border)", background: "var(--code-surface)" }}>
            <div className="flex items-center justify-between px-3 py-2 border-b flex-wrap gap-2" style={{ borderColor: "var(--code-border)" }}>
              <div className="flex items-center gap-1">
                {Object.keys(sdkCode).map((lang) => (
                  <button
                    key={lang}
                    type="button"
                    onClick={() => setActiveSdk(lang)}
                    className="relative px-3 h-7 rounded text-[12px] font-mono transition-colors cursor-pointer"
                    style={{
                      color: activeSdk === lang ? "#ffffff" : "rgba(255,255,255,0.5)",
                    }}
                  >
                    {activeSdk === lang && (
                      <motion.span
                        layoutId="sdkActiveTab"
                        transition={{ duration: 0.22, ease: [0.2, 0.8, 0.2, 1] }}
                        className="absolute inset-0 rounded"
                        style={{ background: "rgba(56, 189, 248, 0.16)", border: "1px solid rgba(56, 189, 248, 0.35)" }}
                      />
                    )}
                    <span className="relative z-10">{lang}</span>
                  </button>
                ))}
              </div>

              <button
                type="button"
                onClick={handleCopySdk}
                className="inline-flex items-center gap-1.5 px-2.5 h-7 rounded text-[12px] font-mono transition-colors cursor-pointer"
                style={{ color: copiedSdk ? "#34d399" : "rgba(255,255,255,0.6)" }}
              >
                {copiedSdk ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                {copiedSdk ? "Copied" : "Copy"}
              </button>
            </div>

            <motion.pre
              key={activeSdk}
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ duration: 0.18 }}
              className="p-6 overflow-x-auto text-[13px] leading-7"
              style={{ fontFamily: "var(--font-mono)" }}
            >
              <SyntaxHighlight code={sdkCode[activeSdk].code} language={sdkCode[activeSdk].lang} showLineNumbers />
            </motion.pre>
          </div>
        </div>
      </section>

      {/* ── PRICING (#pricing) ── */}
      <section id="pricing" className="py-24 px-6" style={{ background: "var(--canvas-soft)" }}>
        <div className="max-w-5xl mx-auto">
          <div className="text-center mb-12">
            <p className="caption-mono mb-3" style={{ color: "var(--mute)" }}>Pricing</p>
            <h2 className="display-lg mb-4" style={{ color: "var(--ink)" }}>Simple, transparent pricing.</h2>
            <p className="body-lg" style={{ color: "var(--body)" }}>No hidden fees. Cancel any time.</p>
          </div>

          <div className="grid md:grid-cols-3 gap-5 items-stretch">
            {pricing.map((plan) => (
              <div
                key={plan.name}
                className="rounded-xl p-8 flex flex-col transition-transform duration-150 hover:-translate-y-0.5"
                style={
                  plan.featured
                    ? { background: "var(--code-bg)", border: "1px solid var(--link)", boxShadow: "var(--shadow-4)" }
                    : { background: "var(--canvas)", border: "1px solid var(--hairline)", boxShadow: "var(--shadow-2)" }
                }
              >
                <div className="mb-6">
                  <h3 className="display-sm mb-1" style={{ color: plan.featured ? "#ffffff" : "var(--ink)" }}>
                    {plan.name}
                  </h3>
                  <p className="body-sm mb-4" style={{ color: plan.featured ? "rgba(255,255,255,0.65)" : "var(--mute)" }}>
                    {plan.desc}
                  </p>
                  <div className="display-xl" style={{ color: plan.featured ? "#ffffff" : "var(--ink)" }}>
                    {plan.price}
                    {plan.period && (
                      <span className="text-base font-medium" style={{ color: plan.featured ? "rgba(255,255,255,0.55)" : "var(--mute)" }}>
                        {plan.period}
                      </span>
                    )}
                  </div>
                </div>

                <ul className="space-y-2.5 flex-1 mb-8">
                  {plan.features.map((f) => (
                    <li key={f} className="flex items-start gap-2 body-sm" style={{ color: plan.featured ? "rgba(255,255,255,0.8)" : "var(--body)" }}>
                      <Check className="w-4 h-4 flex-shrink-0 mt-0.5" style={{ color: plan.featured ? "#34d399" : "var(--success)" }} />
                      {f}
                    </li>
                  ))}
                </ul>

                <Link href="/register" className="w-full">
                  <button
                    className="w-full h-10 rounded-[var(--radius-sm)] text-[14px] font-medium transition-opacity hover:opacity-90 active:scale-[0.985] cursor-pointer"
                    style={
                      plan.featured
                        ? { background: "#ffffff", color: "#111318", border: "none" }
                        : { background: "var(--primary)", color: "var(--on-primary)", border: "none" }
                    }
                  >
                    {plan.cta}
                  </button>
                </Link>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ── ENGINEERING BLOG (#blog) ── */}
      <section id="blog" className="py-24 px-6 border-t" style={{ background: "var(--canvas)", borderColor: "var(--hairline)" }}>
        <div className="max-w-5xl mx-auto">
          <div className="text-center mb-12">
            <p className="caption-mono mb-3" style={{ color: "var(--link)" }}>Engineering Blog</p>
            <h2 className="display-lg mb-3" style={{ color: "var(--ink)" }}>How FlagFlow is built under the hood.</h2>
            <p className="body-md" style={{ color: "var(--body)" }}>
              Click any article to read the architecture notes and code.
            </p>
          </div>

          <div className="grid md:grid-cols-3 gap-5">
            {blogPosts.map((post) => (
              <button
                key={post.id}
                type="button"
                onClick={() => setActivePost(post)}
                className="card text-left flex flex-col justify-between transition-all duration-150 hover:-translate-y-0.5 hover:border-[var(--hairline-strong)] cursor-pointer group"
              >
                <div>
                  <p className="caption-mono mb-2.5" style={{ color: "var(--link)" }}>{post.date}</p>
                  <h3 className="text-[17px] font-semibold leading-snug mb-2" style={{ color: "var(--ink)" }}>
                    {post.title}
                  </h3>
                  <p className="body-sm" style={{ color: "var(--body)" }}>{post.summary}</p>
                </div>
                <div className="mt-5 inline-flex items-center gap-1.5 text-[13px] font-medium" style={{ color: "var(--link)" }}>
                  Read article
                  <ArrowRight className="w-3.5 h-3.5 transition-transform group-hover:translate-x-[3px]" strokeWidth={1.75} />
                </div>
              </button>
            ))}
          </div>
        </div>
      </section>

      {/* ── FAQ (Open-in-full per taste-skill) ── */}
      <section id="faq" className="py-24 px-6 border-t" style={{ background: "var(--canvas-soft)", borderColor: "var(--hairline)" }}>
        <div className="max-w-3xl mx-auto">
          <div className="text-center mb-12">
            <p className="caption-mono mb-3" style={{ color: "var(--mute)" }}>FAQ</p>
            <h2 className="display-lg" style={{ color: "var(--ink)" }}>Common questions.</h2>
          </div>

          <div className="divide-y border-y" style={{ borderColor: "var(--hairline)" }}>
            {faqs.map((faq) => (
              <div key={faq.q} className="py-5" style={{ borderColor: "var(--hairline)" }}>
                <h3 className="text-[15px] font-semibold mb-1.5" style={{ color: "var(--ink)" }}>{faq.q}</h3>
                <p className="body-sm" style={{ color: "var(--body)", lineHeight: 1.65 }}>{faq.a}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ── CTA BAND ── */}
      <section className="py-24 px-6 border-t" style={{ background: "var(--code-bg)", borderColor: "var(--code-border)" }}>
        <div className="max-w-3xl mx-auto text-center">
          <h2 className="display-lg mb-4" style={{ color: "#ffffff" }}>Deploy with confidence today.</h2>
          <p className="body-lg mb-8" style={{ color: "rgba(255,255,255,0.65)" }}>
            Spin up your first project and evaluate flags in under 2 minutes.
          </p>
          <div className="flex items-center justify-center gap-3 flex-wrap">
            <Link href="/register">
              <button
                className="h-11 rounded-[var(--radius-sm)] font-medium transition-opacity hover:opacity-90 active:scale-[0.985] px-6 cursor-pointer"
                style={{ background: "#ffffff", color: "#111318", fontSize: 15, border: "none" }}
              >
                Start for free
              </button>
            </Link>
            <a href="#demo" className="no-underline">
              <button
                className="h-11 rounded-[var(--radius-sm)] font-medium transition-colors active:scale-[0.985] px-6 cursor-pointer"
                style={{
                  background: "transparent",
                  color: "rgba(255,255,255,0.88)",
                  fontSize: 15,
                  border: "1px solid rgba(255,255,255,0.24)",
                }}
              >
                View live demo
              </button>
            </a>
          </div>
        </div>
      </section>

      {/* ── FOOTER ── */}
      <footer className="py-16 px-6 border-t" style={{ background: "var(--canvas)", borderColor: "var(--hairline)" }}>
        <div className="max-w-6xl mx-auto">
          <div className="flex flex-col md:flex-row justify-between gap-8">
            <div>
              <div className="flex items-center gap-2 mb-3">
                <div className="w-6 h-6 rounded-[4px] flex items-center justify-center" style={{ background: "var(--ink)" }}>
                  <svg width="10" height="10" viewBox="0 0 14 14" fill="none">
                    <path d="M7 1L13 12H1L7 1Z" fill="var(--on-primary)" />
                  </svg>
                </div>
                <span className="font-semibold text-[14px]" style={{ color: "var(--ink)" }}>FlagFlow</span>
              </div>
              <p className="body-sm" style={{ color: "var(--mute)", maxWidth: 220 }}>
                Feature flags and remote config for modern engineering teams.
              </p>
            </div>

            {[
              {
                heading: "Product",
                links: [
                  { label: "Features", href: "#features" },
                  { label: "Live Demo", href: "#demo" },
                  { label: "Pricing", href: "#pricing" },
                  { label: "FAQ", href: "#faq" },
                ],
              },
              {
                heading: "Developers",
                links: [
                  { label: "SDK Docs", href: "#docs" },
                  { label: "Swagger API", href: "http://localhost:8080/swagger-ui.html" },
                  { label: "Engineering Blog", href: "#blog" },
                ],
              },
              {
                heading: "Account",
                links: [
                  { label: "Sign in", href: "/login" },
                  { label: "Create account", href: "/register" },
                  { label: "Forgot password", href: "/forgot-password" },
                ],
              },
            ].map((col) => (
              <div key={col.heading}>
                <h3 className="caption-mono mb-3" style={{ color: "var(--ink)" }}>{col.heading}</h3>
                <ul className="space-y-2">
                  {col.links.map((link) => (
                    <li key={link.label}>
                      {link.href.startsWith("/") ? (
                        <Link href={link.href} className="body-sm hover:underline" style={{ color: "var(--mute)", textDecoration: "none" }}>
                          {link.label}
                        </Link>
                      ) : (
                        <a
                          href={link.href}
                          target={link.href.startsWith("http") ? "_blank" : undefined}
                          rel={link.href.startsWith("http") ? "noreferrer" : undefined}
                          className="body-sm hover:underline"
                          style={{ color: "var(--mute)", textDecoration: "none" }}
                        >
                          {link.label}
                        </a>
                      )}
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>

          <div className="mt-12 pt-6 border-t flex items-center justify-between flex-wrap gap-4" style={{ borderColor: "var(--hairline)" }}>
            <p className="text-[12px]" style={{ color: "var(--mute)" }}>© {new Date().getFullYear()} FlagFlow. All rights reserved.</p>
            <div className="flex items-center gap-4">
              <a href="#features" className="text-[12px] hover:underline" style={{ color: "var(--mute)", textDecoration: "none" }}>Platform</a>
              <a href="#docs" className="text-[12px] hover:underline" style={{ color: "var(--mute)", textDecoration: "none" }}>Docs</a>
              <a href="#blog" className="text-[12px] hover:underline" style={{ color: "var(--mute)", textDecoration: "none" }}>Blog</a>
            </div>
          </div>
        </div>
      </footer>

      {/* ── BLOG ARTICLE READER MODAL ── */}
      <AnimatePresence>
        {activePost && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/55 backdrop-blur-[2px]"
            onClick={() => setActivePost(null)}
          >
            <motion.div
              initial={{ opacity: 0, y: 12, scale: 0.98 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 8, scale: 0.98 }}
              transition={{ duration: 0.2, ease: EASE_ENTER }}
              className="w-full max-w-2xl rounded-xl overflow-hidden border"
              style={{ background: "var(--canvas)", borderColor: "var(--hairline)", boxShadow: "var(--shadow-5)" }}
              onClick={(e) => e.stopPropagation()}
            >
              <div className="flex items-start justify-between gap-4 px-6 py-5 border-b" style={{ borderColor: "var(--hairline)" }}>
                <div>
                  <p className="caption-mono mb-1" style={{ color: "var(--link)" }}>{activePost.date}</p>
                  <h3 className="display-sm" style={{ color: "var(--ink)" }}>{activePost.title}</h3>
                </div>
                <button
                  type="button"
                  onClick={() => setActivePost(null)}
                  aria-label="Close article"
                  className="p-1.5 rounded-md text-[var(--mute)] hover:text-[var(--ink)] hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
              <div className="p-6 space-y-5">
                <p className="body-md" style={{ color: "var(--body)", lineHeight: 1.7 }}>{activePost.body}</p>
                <div className="rounded-lg overflow-hidden border" style={{ background: "var(--code-bg)", borderColor: "var(--code-border)" }}>
                  <pre className="p-4 text-[13px] leading-6 overflow-x-auto">
                    <SyntaxHighlight code={activePost.code} language={activePost.codeLang} showLineNumbers />
                  </pre>
                </div>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
