"use client";
import { Suspense, useState } from "react";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { ArrowRight, Eye, EyeOff, Users } from "lucide-react";
import { toast } from "sonner";
import { apiFetch, setAuthToken, setAuthUser } from "@/lib/api";
import { ThemeToggle } from "@/components/ThemeToggle";

function AcceptInviteForm() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const [token, setToken] = useState(() => searchParams.get("token")?.trim() || "");
  const [name, setName] = useState("");
  const [password, setPassword] = useState("");
  const [showPass, setShowPass] = useState(false);
  const [loading, setLoading] = useState(false);

  const handleAccept = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token.trim()) {
      toast.error("Invitation token is required");
      return;
    }
    if (password.length < 8) {
      toast.error("Password must be at least 8 characters");
      return;
    }
    setLoading(true);
    try {
      const res = await apiFetch("/auth/invitations/accept", {
        method: "POST",
        body: JSON.stringify({
          token: token.trim(),
          name: name.trim(),
          password,
        }),
      });
      if (res?.token) {
        setAuthToken(res.token);
        setAuthUser(res);
      }
      toast.success("Invitation accepted! Welcome to FlagFlow.");
      router.push("/app");
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Failed to accept invitation";
      toast.error(message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      className="rounded-xl p-8"
      style={{
        background: "var(--canvas)",
        border: "1px solid var(--hairline)",
        boxShadow: "var(--shadow-4)",
      }}
    >
      <div className="mb-6">
        <div
          className="w-9 h-9 rounded-lg flex items-center justify-center mb-3"
          style={{ background: "var(--link-bg-soft)", color: "var(--link)" }}
        >
          <Users className="w-4 h-4" strokeWidth={1.75} />
        </div>
        <h1 className="display-md mb-1" style={{ color: "var(--ink)" }}>
          Accept team invite
        </h1>
        <p className="body-sm" style={{ color: "var(--mute)" }}>
          Set your name and password to join the organization on FlagFlow.
        </p>
      </div>

      <form onSubmit={handleAccept} className="space-y-4">
        <div>
          <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>
            Invitation Token
          </label>
          <input
            type="text"
            value={token}
            onChange={(e) => setToken(e.target.value)}
            placeholder="Paste invitation token"
            className="form-input font-mono text-[13px]"
            required
          />
        </div>

        <div>
          <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>
            Full Name
          </label>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Ada Lovelace"
            className="form-input"
            required
          />
        </div>

        <div>
          <label className="block text-[12px] font-medium mb-1.5" style={{ color: "var(--ink)" }}>
            Password
          </label>
          <div className="relative">
            <input
              type={showPass ? "text" : "password"}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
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
              {showPass ? (
                <EyeOff className="w-4 h-4" strokeWidth={1.5} />
              ) : (
                <Eye className="w-4 h-4" strokeWidth={1.5} />
              )}
            </button>
          </div>
        </div>

        <button type="submit" disabled={loading} className="btn-primary w-full">
          {loading ? "Joining workspace..." : "Join Workspace"}
          <ArrowRight className="w-4 h-4" strokeWidth={1.5} />
        </button>
      </form>

      <p className="text-[12px] text-center mt-5" style={{ color: "var(--mute)" }}>
        Already have an account?{" "}
        <Link href="/login" className="font-medium no-underline" style={{ color: "var(--link)" }}>
          Sign in
        </Link>
      </p>
    </div>
  );
}

export default function AcceptInvitePage() {
  return (
    <div
      className="min-h-screen flex flex-col items-center justify-center p-4 relative"
      style={{ background: "var(--canvas-soft)", fontFamily: "var(--font-sans)" }}
    >
      <div className="fixed top-4 right-4 z-20">
        <ThemeToggle showLabel />
      </div>

      <Link href="/" className="flex items-center gap-2 mb-8 no-underline">
        <div className="w-7 h-7 rounded-[6px] flex items-center justify-center" style={{ background: "var(--ink)" }}>
          <svg width="12" height="12" viewBox="0 0 14 14" fill="none">
            <path d="M7 1L13 12H1L7 1Z" fill="var(--on-primary)" />
          </svg>
        </div>
        <span className="font-semibold text-[15px]" style={{ color: "var(--ink)", letterSpacing: "-0.02em" }}>
          FlagFlow
        </span>
      </Link>

      <motion.div
        initial={{ opacity: 0, y: 16 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.25 }}
        className="w-full max-w-sm"
      >
        <Suspense fallback={<div className="rounded-xl p-8 text-center text-sm" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)", color: "var(--mute)" }}>Loading...</div>}>
          <AcceptInviteForm />
        </Suspense>
      </motion.div>
    </div>
  );
}
