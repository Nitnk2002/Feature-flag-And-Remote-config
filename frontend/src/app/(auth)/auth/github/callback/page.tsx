"use client";
import { Suspense, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import Link from "next/link";
import { toast } from "sonner";
import { apiFetch, setAuthToken, setAuthUser } from "@/lib/api";

function GitHubCallbackContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = searchParams.get("code");
    const oauthError = searchParams.get("error_description") || searchParams.get("error");

    if (oauthError) {
      setError(oauthError);
      return;
    }

    if (!code) {
      setError("Missing GitHub authorization code.");
      return;
    }

    let cancelled = false;
    (async () => {
      try {
        const response = await apiFetch("/auth/github/callback", {
          method: "POST",
          body: JSON.stringify({ code }),
        });
        if (cancelled) return;
        setAuthToken(response.token);
        setAuthUser(response);
        toast.success(`Signed in with GitHub as ${response.name}!`);
        const nextUrl =
          response.orgSlug && response.projectSlug
            ? `/app/${response.orgSlug}/${response.projectSlug}/dashboard`
            : `/app/dashboard`;
        router.replace(nextUrl);
      } catch (err: any) {
        if (!cancelled) {
          setError(err.message || "GitHub sign-in failed.");
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [searchParams, router]);

  return (
    <div
      className="min-h-screen flex flex-col items-center justify-center p-4"
      style={{ background: "var(--canvas-soft)", fontFamily: "var(--font-sans)" }}
    >
      <div
        className="w-full max-w-sm rounded-xl p-8 text-center space-y-4"
        style={{
          background: "var(--canvas)",
          border: "1px solid var(--hairline)",
          boxShadow: "var(--shadow-4)",
        }}
      >
        {error ? (
          <>
            <h1 className="display-sm" style={{ color: "var(--ink)" }}>GitHub Sign-In Failed</h1>
            <p className="body-sm" style={{ color: "var(--error)" }}>{error}</p>
            <Link href="/login" className="btn-primary w-full inline-flex">
              Back to sign in
            </Link>
          </>
        ) : (
          <>
            <div className="w-6 h-6 border-2 border-[var(--hairline-strong)] border-t-[var(--link)] rounded-full animate-spin mx-auto" />
            <h1 className="display-sm" style={{ color: "var(--ink)" }}>Signing in with GitHub...</h1>
            <p className="body-sm" style={{ color: "var(--mute)" }}>
              Completing authentication with FlagFlow.
            </p>
          </>
        )}
      </div>
    </div>
  );
}

export default function GitHubCallbackPage() {
  return (
    <Suspense
      fallback={
        <div
          className="min-h-screen flex items-center justify-center"
          style={{ background: "var(--canvas-soft)", color: "var(--mute)" }}
        >
          Loading...
        </div>
      }
    >
      <GitHubCallbackContent />
    </Suspense>
  );
}
