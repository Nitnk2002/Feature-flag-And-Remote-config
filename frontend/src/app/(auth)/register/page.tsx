"use client";
import { useState } from "react";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowLeft, ArrowRight, Eye, EyeOff, MailCheck } from "lucide-react";
import { toast } from "sonner";
import { apiFetch } from "@/lib/api";
import { ThemeToggle } from "@/components/ThemeToggle";
import { AuthProductShowcase } from "@/components/auth/AuthProductShowcase";

const EASE_ENTER = [0.22, 1, 0.36, 1] as const;

export default function RegisterPage() {
  const router = useRouter();
  const [step, setStep] = useState<"details" | "otp">("details");
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [otp, setOtp] = useState("");
  const [devOtp, setDevOtp] = useState<string | null>(null);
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
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Could not check GitHub OAuth configuration";
      toast.error(message);
    } finally {
      setGithubLoading(false);
    }
  };

  const requestSignupOtp = async () => {
    const res = await apiFetch("/auth/signup/send-otp", {
      method: "POST",
      body: JSON.stringify({
        name: name.trim(),
        email: email.trim(),
      }),
    });
    if (res?.devOtp) {
      setDevOtp(res.devOtp);
      setOtp(res.devOtp);
    }
    toast.success(res?.message || "Verification code sent to your email.");
    setStep("otp");
  };

  const handleRegister = async (e: React.FormEvent) => {
    e.preventDefault();
    if (password.length < 8) {
      toast.error("Password must be at least 8 characters");
      return;
    }
    setLoading(true);
    try {
      await requestSignupOtp();
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Could not send verification code";
      toast.error(message);
    } finally {
      setLoading(false);
    }
  };

  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!/^\d{6}$/.test(otp.trim())) {
      toast.error("Enter the 6-digit verification code from your email");
      return;
    }
    setLoading(true);
    try {
      await apiFetch("/auth/signup/verify", {
        method: "POST",
        body: JSON.stringify({
          name: name.trim(),
          username: email.trim(),
          email: email.trim(),
          password,
          otp: otp.trim(),
        }),
      });
      toast.success("Email verified and account created! Please sign in.");
      router.push("/login");
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "OTP verification failed";
      toast.error(message);
    } finally {
      setLoading(false);
    }
  };

  const handleResendOtp = async () => {
    setLoading(true);
    try {
      await requestSignupOtp();
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Could not resend verification code";
      toast.error(message);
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
      <AuthProductShowcase mode="register" />

      {/* Right: Clean Architectural Create-Account Column */}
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
          className="w-full max-w-[380px] mx-auto my-auto py-3"
        >
          {step === "details" ? (
            <>
              <div className="mb-4">
                <h1 className="display-md mb-1" style={{ color: "var(--ink)" }}>
                  Create your account
                </h1>
                <p className="text-[14px]" style={{ color: "var(--mute)" }}>
                  Provisions an isolated organization and default project automatically.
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

              <div className="flex items-center gap-3 my-3.5">
                <div className="flex-1 h-px" style={{ background: "var(--hairline)" }} />
                <span className="text-[12px]" style={{ color: "var(--mute)" }}>
                  or register with email
                </span>
                <div className="flex-1 h-px" style={{ background: "var(--hairline)" }} />
              </div>

              <form onSubmit={handleRegister} className="space-y-3">
                <div>
                  <label htmlFor="reg-name" className="block text-[13px] font-medium mb-1" style={{ color: "var(--ink)" }}>
                    Full name
                  </label>
                  <input
                    id="reg-name"
                    type="text"
                    autoComplete="name"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="Jane Doe"
                    className="form-input h-10 text-[14px]"
                    required
                  />
                </div>

                <div>
                  <label htmlFor="reg-email" className="block text-[13px] font-medium mb-1" style={{ color: "var(--ink)" }}>
                    Email
                  </label>
                  <input
                    id="reg-email"
                    type="email"
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="you@company.dev"
                    className="form-input h-10 text-[14px]"
                    required
                  />
                </div>

                <div>
                  <label htmlFor="reg-password" className="block text-[13px] font-medium mb-1" style={{ color: "var(--ink)" }}>
                    Password
                  </label>
                  <div className="relative">
                    <input
                      id="reg-password"
                      type={showPass ? "text" : "password"}
                      autoComplete="new-password"
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="At least 8 characters"
                      className="form-input h-10 pr-10 text-[14px]"
                      minLength={8}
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
                      Sending verification code...
                    </span>
                  ) : (
                    <>
                      Continue
                      <ArrowRight className="w-4 h-4 transition-transform group-hover:translate-x-[3px]" strokeWidth={1.75} />
                    </>
                  )}
                </button>
              </form>
            </>
          ) : (
            <>
              <div className="mb-5">
                <div
                  className="w-9 h-9 rounded-lg flex items-center justify-center mb-3"
                  style={{ background: "var(--link-bg-soft)", color: "var(--link)" }}
                >
                  <MailCheck className="w-4 h-4" strokeWidth={1.75} />
                </div>
                <h1 className="display-md mb-1" style={{ color: "var(--ink)" }}>
                  Verify your email
                </h1>
                <p className="text-[14px]" style={{ color: "var(--mute)" }}>
                  Enter the 6-digit code sent to <strong style={{ color: "var(--ink)" }}>{email}</strong>.
                </p>
              </div>

              {devOtp && (
                <div
                  className="mb-4 p-3 rounded-lg text-[12px] space-y-1"
                  style={{
                    background: "var(--link-bg-soft)",
                    border: "1px solid var(--link-border)",
                    color: "var(--link-deep)",
                  }}
                >
                  <div className="font-medium">Local dev OTP (auto-filled):</div>
                  <code className="block font-mono text-[13px] font-semibold tracking-widest">{devOtp}</code>
                </div>
              )}

              <form onSubmit={handleVerifyOtp} className="space-y-4">
                <div>
                  <label htmlFor="reg-otp" className="block text-[13px] font-medium mb-1" style={{ color: "var(--ink)" }}>
                    6-digit verification code
                  </label>
                  <input
                    id="reg-otp"
                    type="text"
                    inputMode="numeric"
                    autoComplete="one-time-code"
                    maxLength={6}
                    value={otp}
                    onChange={(e) => setOtp(e.target.value.replace(/\D/g, "").slice(0, 6))}
                    placeholder="123456"
                    className="form-input h-11 text-center font-mono text-[18px] tracking-[0.3em]"
                    required
                  />
                </div>

                <button
                  type="submit"
                  disabled={loading}
                  className="btn-primary w-full h-10 group"
                  style={{ cursor: loading ? "wait" : "pointer" }}
                >
                  {loading ? "Verifying code..." : "Verify & create account"}
                  <ArrowRight className="w-4 h-4 transition-transform group-hover:translate-x-[3px]" strokeWidth={1.75} />
                </button>
              </form>

              <div className="flex items-center justify-between mt-4 text-[13px]">
                <button
                  type="button"
                  onClick={() => {
                    setStep("details");
                    setOtp("");
                    setDevOtp(null);
                  }}
                  className="inline-flex items-center gap-1 cursor-pointer"
                  style={{ color: "var(--mute)" }}
                >
                  <ArrowLeft className="w-3.5 h-3.5" /> Change email
                </button>
                <button
                  type="button"
                  disabled={loading}
                  onClick={handleResendOtp}
                  className="font-medium cursor-pointer"
                  style={{ color: "var(--link)" }}
                >
                  Resend code
                </button>
              </div>
            </>
          )}

          <p className="text-center text-[13.5px] mt-4" style={{ color: "var(--mute)" }}>
            Already have an account?{" "}
            <Link href="/login" className="font-medium hover:underline" style={{ color: "var(--link)", textDecoration: "none" }}>
              Sign in
            </Link>
          </p>
        </motion.div>

        {/* Bottom legal */}
        <p className="text-center text-[12px]" style={{ color: "var(--mute)" }}>
          No credit card required · Free Hobby workspace included.
        </p>
      </div>
    </div>
  );
}
