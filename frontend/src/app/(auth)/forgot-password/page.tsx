"use client";
import { useState } from "react";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowLeft, CheckCircle2, Eye, EyeOff, KeyRound } from "lucide-react";
import { toast } from "sonner";
import { apiFetch } from "@/lib/api";
import { ThemeToggle } from "@/components/ThemeToggle";

export default function ForgotPasswordPage() {
  const router = useRouter();
  const [step, setStep] = useState<"request" | "reset" | "done">("request");
  const [username, setUsername] = useState("");
  const [token, setToken] = useState("");
  const [devResetToken, setDevResetToken] = useState<string | null>(null);
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPass, setShowPass] = useState(false);
  const [loading, setLoading] = useState(false);

  const handleRequestReset = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    try {
      const res = await apiFetch("/auth/forgot-password", {
        method: "POST",
        body: JSON.stringify({ username }),
      });
      toast.success(res.message || "Reset code generated.");
      if (res.devResetToken) {
        setDevResetToken(res.devResetToken);
        setToken(res.devResetToken);
      }
      setStep("reset");
    } catch (err: any) {
      toast.error(err.message || "Failed to request password reset");
    } finally {
      setLoading(false);
    }
  };

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (newPassword.length < 8) {
      toast.error("Password must be at least 8 characters");
      return;
    }
    if (newPassword !== confirmPassword) {
      toast.error("Passwords do not match");
      return;
    }
    setLoading(true);
    try {
      const res = await apiFetch("/auth/reset-password", {
        method: "POST",
        body: JSON.stringify({ token, newPassword }),
      });
      toast.success(res.message || "Password reset successfully!");
      setStep("done");
    } catch (err: any) {
      toast.error(err.message || "Failed to reset password");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      className="min-h-screen flex flex-col items-center justify-center p-4 relative"
      style={{ background: "var(--canvas-soft)", fontFamily: "var(--font-sans)" }}
    >
      <div className="fixed top-4 right-4 z-20">
        <ThemeToggle showLabel />
      </div>

      {/* Logo */}
      <Link href="/" className="flex items-center gap-2 mb-8 no-underline">
        <div className="w-7 h-7 rounded-[6px] flex items-center justify-center" style={{ background: "var(--ink)" }}>
          <svg width="12" height="12" viewBox="0 0 14 14" fill="none">
            <path d="M7 1L13 12H1L7 1Z" fill="var(--on-primary)" />
          </svg>
        </div>
        <span className="font-semibold text-[15px]" style={{ color: "var(--ink)", letterSpacing: "-0.02em" }}>FlagFlow</span>
      </Link>

      <motion.div
        initial={{ opacity: 0, y: 16 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.25 }}
        className="w-full max-w-sm"
      >
        <div
          className="rounded-xl p-8"
          style={{
            background: "var(--canvas)",
            border: "1px solid var(--hairline)",
            boxShadow: "var(--shadow-4)",
          }}
        >
          {step === "request" && (
            <>
              <div className="mb-6">
                <div
                  className="w-9 h-9 rounded-lg flex items-center justify-center mb-3"
                  style={{ background: "var(--link-bg-soft)", color: "var(--link)" }}
                >
                  <KeyRound className="w-4 h-4" strokeWidth={1.75} />
                </div>
                <h1 className="display-md mb-1" style={{ color: "var(--ink)" }}>Forgot password</h1>
                <p className="body-sm" style={{ color: "var(--mute)" }}>
                  Enter your username or email to generate a 15-minute password reset code.
                </p>
              </div>

              <form onSubmit={handleRequestReset} className="space-y-4">
                <div>
                  <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>
                    Username or Email
                  </label>
                  <input
                    type="text"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    placeholder="you@example.com"
                    className="form-input"
                    required
                  />
                </div>

                <button type="submit" disabled={loading} className="btn-primary w-full">
                  {loading ? "Generating reset code..." : "Send reset code"}
                </button>
              </form>
            </>
          )}

          {step === "reset" && (
            <>
              <div className="mb-5">
                <h1 className="display-md mb-1" style={{ color: "var(--ink)" }}>Reset password</h1>
                <p className="body-sm" style={{ color: "var(--mute)" }}>
                  Enter your reset code and choose a new password.
                </p>
              </div>

              {devResetToken && (
                <div
                  className="mb-4 p-3 rounded-lg text-[12px] space-y-1"
                  style={{
                    background: "var(--link-bg-soft)",
                    border: "1px solid var(--link-border)",
                    color: "var(--link-deep)",
                  }}
                >
                  <div className="font-medium">Local dev reset code (auto-filled):</div>
                  <code className="block font-mono text-[11px] break-all">{devResetToken}</code>
                </div>
              )}

              <form onSubmit={handleResetPassword} className="space-y-4">
                <div>
                  <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>
                    Reset Code
                  </label>
                  <input
                    type="text"
                    value={token}
                    onChange={(e) => setToken(e.target.value)}
                    placeholder="Paste your reset code"
                    className="form-input font-mono text-[13px]"
                    required
                  />
                </div>

                <div>
                  <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>
                    New Password
                  </label>
                  <div className="relative">
                    <input
                      type={showPass ? "text" : "password"}
                      value={newPassword}
                      onChange={(e) => setNewPassword(e.target.value)}
                      placeholder="At least 8 characters"
                      className="form-input pr-10"
                      required
                      minLength={8}
                    />
                    <button
                      type="button"
                      onClick={() => setShowPass(!showPass)}
                      className="absolute right-3 top-1/2 -translate-y-1/2"
                      style={{ color: "var(--mute)" }}
                      aria-label={showPass ? "Hide password" : "Show password"}
                    >
                      {showPass ? <EyeOff className="w-4 h-4" strokeWidth={1.5} /> : <Eye className="w-4 h-4" strokeWidth={1.5} />}
                    </button>
                  </div>
                </div>

                <div>
                  <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>
                    Confirm New Password
                  </label>
                  <input
                    type={showPass ? "text" : "password"}
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder="Re-enter your new password"
                    className="form-input"
                    required
                    minLength={8}
                  />
                </div>

                <button type="submit" disabled={loading} className="btn-primary w-full">
                  {loading ? "Updating password..." : "Reset password"}
                </button>
              </form>
            </>
          )}

          {step === "done" && (
            <div className="text-center py-2 space-y-4">
              <div
                className="w-11 h-11 rounded-full flex items-center justify-center mx-auto"
                style={{ background: "var(--success-soft)", color: "var(--success)" }}
              >
                <CheckCircle2 className="w-6 h-6" strokeWidth={1.75} />
              </div>
              <div>
                <h1 className="display-sm mb-1" style={{ color: "var(--ink)" }}>Password updated</h1>
                <p className="body-sm" style={{ color: "var(--mute)" }}>
                  Your password has been reset. You can now sign in with your new password.
                </p>
              </div>
              <button
                type="button"
                onClick={() => router.push("/login")}
                className="btn-primary w-full"
              >
                Back to sign in
              </button>
            </div>
          )}

          {step !== "done" && (
            <div className="mt-5 text-center">
              <Link
                href="/login"
                className="inline-flex items-center gap-1.5 text-[12px] font-medium hover:underline"
                style={{ color: "var(--mute)", textDecoration: "none" }}
              >
                <ArrowLeft className="w-3.5 h-3.5" strokeWidth={1.5} />
                Back to sign in
              </Link>
            </div>
          )}
        </div>
      </motion.div>
    </div>
  );
}
