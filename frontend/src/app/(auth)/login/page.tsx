"use client";
import { useState } from "react";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowRight, Eye, EyeOff } from "lucide-react";
import { toast } from "sonner";
import { apiFetch, setAuthToken, setAuthUser } from "@/lib/api";
import { ThemeToggle } from "@/components/ThemeToggle";
import { AuthProductShowcase } from "@/components/auth/AuthProductShowcase";

const EASE_ENTER = [0.22, 1, 0.36, 1] as const;

export default function LoginPage() {
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPass, setShowPass] = useState(false);
  const [loading, setLoading] = useState(false);
  const [githubLoading, setGithubLoading] = useState(false);
  const [githubNotice, setGithubNotice] = useState<string | null>(null);

  const handleGitHubLogin = async () => {
    setGithubLoading(true);
    setGithubNotice(null);
    try {
      const cfg = await apiFetch("/auth/github/config");
      if (cfg.enabled && cfg.authorizeUrl) {
        window.location.href = cfg.authorizeUrl;
        return;
      }
      const msg =
        cfg.message ||
        "GitHub OAuth is not configured on the backend yet. Set GITHUB_CLIENT_ID and GITHUB_CLIENT_SECRET.";
      setGithubNotice(msg);
      toast.info("GitHub OAuth requires GITHUB_CLIENT_ID & GITHUB_CLIENT_SECRET on the backend.");
    } catch (err: any) {
      toast.error(err.message || "Could not check GitHub OAuth configuration");
    } finally {
      setGithubLoading(false);
    }
  };

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    try {
      const response = await apiFetch("/auth/login", {
        method: "POST",
        body: JSON.stringify({ username: email, password }),
      });
      setAuthToken(response.token);
      setAuthUser(response);
      toast.success(`Welcome back, ${response.name}!`);
      const nextUrl =
        response.orgSlug && response.projectSlug
          ? `/app/${response.orgSlug}/${response.projectSlug}/dashboard`
          : `/app/demo/web-app/dashboard`;
      router.push(nextUrl);
    } catch (err: any) {
      toast.error(err.message || "Login failed");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      className="min-h-screen lg:h-screen lg:overflow-hidden grid grid-cols-1 lg:grid-cols-2"
      style={{ background: "var(--canvas)", fontFamily: "var(--font-sans)" }}
    >
      {/* Left: Real Interactive FlagFlow Showcase */}
      <AuthProductShowcase mode="login" />

      {/* Right: Clean Architectural Sign-In Column */}
      <div className="flex flex-col justify-between p-5 sm:p-7 lg:overflow-y-auto">
        {/* Top bar */}
        <div className="flex items-center justify-between">
          <Link href="/" className="inline-flex items-center gap-2 no-underline group">
            <div
              className="w-7 h-7 rounded-[6px] flex items-center justify-center transition-transform group-hover:-translate-y-[1px]"
              style={{ background: "var(--ink)" }}
            >
              <svg width="12" height="12" viewBox="0 0 14 14" fill="none">
                <path d="M7 1L13 12H1L7 1Z" fill="var(--on-primary)" />
              </svg>
            </div>
            <span className="font-semibold text-[15px]" style={{ color: "var(--ink)", letterSpacing: "-0.02em" }}>
              FlagFlow
            </span>
          </Link>
          <ThemeToggle showLabel />
        </div>

        {/* Form Container */}
        <motion.div
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.4, ease: EASE_ENTER }}
          className="w-full max-w-[380px] mx-auto my-auto py-4"
        >
          <div className="mb-5">
            <h1 className="display-md mb-1" style={{ color: "var(--ink)" }}>
              Sign in to FlagFlow
            </h1>
            <p className="text-[14px]" style={{ color: "var(--mute)" }}>
              Enter your workspace credentials to manage feature flags.
            </p>
          </div>

          {/* GitHub SSO */}
          <button
            type="button"
            onClick={handleGitHubLogin}
            disabled={githubLoading}
            className="btn-secondary w-full h-10 mb-2.5 text-[14px]"
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor">
              <path d="M12 0C5.37 0 0 5.37 0 12c0 5.31 3.435 9.795 8.205 11.385.6.105.825-.255.825-.57 0-.285-.015-1.23-.015-2.235-3.015.555-3.795-.735-4.035-1.41-.135-.345-.72-1.41-1.23-1.695-.42-.225-1.02-.78-.015-.795.945-.015 1.62.87 1.845 1.23 1.08 1.815 2.805 1.305 3.495.99.105-.78.42-1.305.765-1.605-2.67-.3-5.46-1.335-5.46-5.925 0-1.305.465-2.385 1.23-3.225-.12-.3-.54-1.53.12-3.18 0 0 1.005-.315 3.3 1.23.96-.27 1.98-.405 3-.405s2.04.135 3 .405c2.295-1.56 3.3-1.23 3.3-1.23.66 1.65.24 2.88.12 3.18.765.84 1.23 1.905 1.23 3.225 0 4.605-2.805 5.625-5.475 5.925.435.375.81 1.095.81 2.22 0 1.605-.015 2.895-.015 3.3 0 .315.225.69.825.57A12.02 12.02 0 0024 12c0-6.63-5.37-12-12-12z" />
            </svg>
            {githubLoading ? "Connecting to GitHub..." : "Continue with GitHub"}
          </button>

          {githubNotice && (
            <div
              className="mb-3 p-2.5 rounded-lg text-[12px] leading-relaxed"
              style={{
                background: "var(--warning-soft)",
                border: "1px solid var(--warning-border)",
                color: "var(--warning-deep)",
              }}
            >
              {githubNotice}
            </div>
          )}

          <div className="flex items-center gap-3 my-4">
            <div className="flex-1 h-px" style={{ background: "var(--hairline)" }} />
            <span className="text-[12px]" style={{ color: "var(--mute)" }}>
              or sign in with email
            </span>
            <div className="flex-1 h-px" style={{ background: "var(--hairline)" }} />
          </div>

          <form onSubmit={handleLogin} className="space-y-3.5">
            <div>
              <label htmlFor="login-email" className="block text-[13px] font-medium mb-1" style={{ color: "var(--ink)" }}>
                Username or Email
              </label>
              <input
                id="login-email"
                type="text"
                autoComplete="username"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="demo@flagflow.dev"
                className="form-input h-10 text-[14px]"
                required
              />
            </div>

            <div>
              <div className="flex items-center justify-between mb-1">
                <label htmlFor="login-password" className="text-[13px] font-medium" style={{ color: "var(--ink)" }}>
                  Password
                </label>
                <Link
                  href="/forgot-password"
                  className="text-[12.5px] font-medium hover:underline"
                  style={{ color: "var(--link)", textDecoration: "none" }}
                >
                  Forgot password?
                </Link>
              </div>
              <div className="relative">
                <input
                  id="login-password"
                  type={showPass ? "text" : "password"}
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="form-input h-10 pr-10 text-[14px]"
                  required
                />
                <button
                  type="button"
                  onClick={() => setShowPass(!showPass)}
                  aria-label={showPass ? "Hide password" : "Show password"}
                  className="absolute right-3 top-1/2 -translate-y-1/2 p-1 rounded hover:bg-[var(--canvas-soft-2)] transition-colors cursor-pointer"
                  style={{ color: "var(--mute)" }}
                >
                  {showPass ? <EyeOff className="w-4 h-4" strokeWidth={1.5} /> : <Eye className="w-4 h-4" strokeWidth={1.5} />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={loading}
              className="btn-primary w-full h-10 mt-1 group"
              style={{ cursor: loading ? "wait" : "pointer" }}
            >
              {loading ? (
                <span className="flex items-center justify-center gap-2">
                  <div className="w-4 h-4 border-2 border-current/30 border-t-current rounded-full animate-spin" />
                  Signing in...
                </span>
              ) : (
                <>
                  Sign in
                  <ArrowRight className="w-4 h-4 transition-transform group-hover:translate-x-[3px]" strokeWidth={1.75} />
                </>
              )}
            </button>
          </form>

          <p className="text-center text-[13.5px] mt-5" style={{ color: "var(--mute)" }}>
            New to FlagFlow?{" "}
            <Link href="/register" className="font-medium hover:underline" style={{ color: "var(--link)", textDecoration: "none" }}>
              Create an account
            </Link>
          </p>
        </motion.div>

        {/* Bottom legal */}
        <p className="text-center text-[12px]" style={{ color: "var(--mute)" }}>
          By signing in, you agree to our{" "}
          <Link href="/#features" style={{ color: "var(--body)", textDecoration: "underline" }}>
            Terms
          </Link>{" "}
          and{" "}
          <Link href="/#docs" style={{ color: "var(--body)", textDecoration: "underline" }}>
            Privacy Policy
          </Link>
          .
        </p>
      </div>
    </div>
  );
}
