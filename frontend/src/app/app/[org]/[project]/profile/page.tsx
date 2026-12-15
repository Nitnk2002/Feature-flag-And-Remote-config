"use client";
import { useState, useEffect } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { useTheme } from "next-themes";
import {
  User,
  Mail,
  Building,
  Briefcase,
  Shield,
  Save,
  Lock,
  Eye,
  EyeOff,
  LogOut,
  Sun,
  Moon,
  Monitor,
  Copy,
  Check,
} from "lucide-react";
import { toast } from "sonner";
import { apiFetch, getAuthUser, setAuthUser as saveAuthUser, clearAuthToken } from "@/lib/api";
import { cn } from "@/lib/utils";

export default function ProfilePage() {
  const queryClient = useQueryClient();
  const { theme, setTheme } = useTheme();
  const [isClient, setIsClient] = useState(false);
  const [authUser, setAuthUser] = useState<any>(null);

  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPass, setShowPass] = useState(false);
  const [copiedSlug, setCopiedSlug] = useState(false);

  useEffect(() => {
    setIsClient(true);
    const local = getAuthUser();
    setAuthUser(local);
    if (local?.name) setFullName(local.name);
    if (local?.username) setEmail(local.username);
  }, []);

  const { data: profile } = useQuery({
    queryKey: ["currentUserProfile"],
    queryFn: () => apiFetch("/users/me"),
    enabled: !!authUser,
  });

  useEffect(() => {
    if (profile) {
      setFullName(profile.name || "");
      setEmail(profile.email || profile.username || "");
    }
  }, [profile]);

  const updateProfileMutation = useMutation({
    mutationFn: () =>
      apiFetch("/users/me", {
        method: "PUT",
        body: JSON.stringify({ name: fullName.trim(), email: email.trim() }),
      }),
    onSuccess: (updated: any) => {
      queryClient.invalidateQueries({ queryKey: ["currentUserProfile"] });
      if (authUser) {
        const nextLocal = { ...authUser, name: updated.name };
        saveAuthUser(nextLocal);
        setAuthUser(nextLocal);
      }
      toast.success("Profile updated successfully.");
    },
    onError: (err: any) => toast.error(err.message || "Failed to update profile"),
  });

  const changePasswordMutation = useMutation({
    mutationFn: () =>
      apiFetch("/users/me/password", {
        method: "PUT",
        body: JSON.stringify({ currentPassword, newPassword }),
      }),
    onSuccess: () => {
      setCurrentPassword("");
      setNewPassword("");
      setConfirmPassword("");
      toast.success("Password updated successfully.");
    },
    onError: (err: any) => toast.error(err.message || "Failed to change password"),
  });

  const handlePasswordSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (newPassword.length < 8) {
      toast.error("New password must be at least 8 characters.");
      return;
    }
    if (newPassword !== confirmPassword) {
      toast.error("New passwords do not match.");
      return;
    }
    changePasswordMutation.mutate();
  };

  if (!isClient) return null;

  const displayName = fullName || authUser?.name || "User";
  const initials = displayName
    .split(" ")
    .map((n: string) => n[0])
    .join("")
    .slice(0, 2)
    .toUpperCase();

  return (
    <div className="max-w-4xl mx-auto space-y-6 pb-12" style={{ fontFamily: "var(--font-sans)" }}>
      <div className="flex items-center justify-between flex-wrap gap-3">
        <div>
          <h1 className="display-sm text-[var(--ink)]">User Settings & Profile</h1>
          <p className="body-sm text-[var(--mute)] mt-0.5">
            Update your personal information, password, and interface preferences.
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            clearAuthToken();
            window.location.href = "/login";
          }}
          className="btn-secondary-sm h-9 px-3.5 text-[var(--error-deep)]"
        >
          <LogOut className="w-3.5 h-3.5" /> Sign Out
        </button>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-6 items-start">
        {/* Left Column - Identity Card & Theme */}
        <div className="space-y-5">
          <div
            className="p-6 rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] text-center"
            style={{ boxShadow: "var(--shadow-2)" }}
          >
            <div className="w-20 h-20 rounded-full bg-[var(--ink)] flex items-center justify-center text-[var(--on-primary)] text-2xl font-bold uppercase mx-auto mb-3">
              {initials}
            </div>
            <h2 className="text-[16px] font-semibold text-[var(--ink)] truncate">{displayName}</h2>
            <p className="text-[13px] text-[var(--mute)] mt-0.5 truncate">
              {profile?.email || authUser?.username || "user@example.com"}
            </p>
            <div className="mt-4 inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-[var(--success-soft)] text-[var(--success-deep)] border border-[var(--success-border)] text-[11px] font-medium uppercase">
              <Shield className="w-3 h-3" /> {profile?.role || "VIEWER"}
            </div>
          </div>

          <div
            className="p-5 rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] space-y-3"
            style={{ boxShadow: "var(--shadow-2)" }}
          >
            <div className="text-[13px] font-semibold text-[var(--ink)]">Appearance</div>
            <div className="grid grid-cols-3 gap-1.5">
              {[
                { id: "light", label: "Light", icon: Sun },
                { id: "dark", label: "Dark", icon: Moon },
                { id: "system", label: "Auto", icon: Monitor },
              ].map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  onClick={() => setTheme(opt.id)}
                  className={cn(
                    "flex flex-col items-center justify-center gap-1 py-2 rounded-md border text-[11.5px] font-medium transition-colors cursor-pointer",
                    theme === opt.id
                      ? "bg-[var(--link-bg-soft)] border-[var(--link)] text-[var(--link-deep)]"
                      : "border-[var(--hairline)] text-[var(--mute)] hover:text-[var(--ink)]"
                  )}
                >
                  <opt.icon className="w-3.5 h-3.5" />
                  {opt.label}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* Right Column - Editable Forms */}
        <div className="md:col-span-2 space-y-6">
          {/* Personal Information */}
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!fullName.trim()) return toast.error("Full name is required");
              updateProfileMutation.mutate();
            }}
            className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
            style={{ boxShadow: "var(--shadow-2)" }}
          >
            <div className="px-6 py-4 border-b border-[var(--hairline)]">
              <h3 className="text-[14px] font-semibold text-[var(--ink)]">Personal Information</h3>
            </div>
            <div className="p-6 space-y-4">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label htmlFor="prof-name" className="text-[12px] font-medium text-[var(--mute)] mb-1.5 flex items-center gap-1.5">
                    <User className="w-3.5 h-3.5" /> Full Name
                  </label>
                  <input
                    id="prof-name"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                    className="form-input"
                    required
                  />
                </div>
                <div>
                  <label htmlFor="prof-email" className="text-[12px] font-medium text-[var(--mute)] mb-1.5 flex items-center gap-1.5">
                    <Mail className="w-3.5 h-3.5" /> Email Address
                  </label>
                  <input
                    id="prof-email"
                    type="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    className="form-input"
                    required
                  />
                </div>
              </div>

              <div className="pt-2 flex justify-end">
                <button type="submit" disabled={updateProfileMutation.isPending} className="btn-primary-sm h-9 px-4">
                  <Save className="w-3.5 h-3.5" />
                  {updateProfileMutation.isPending ? "Saving..." : "Save Profile"}
                </button>
              </div>
            </div>
          </form>

          {/* Change Password */}
          <form
            onSubmit={handlePasswordSubmit}
            className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
            style={{ boxShadow: "var(--shadow-2)" }}
          >
            <div className="px-6 py-4 border-b border-[var(--hairline)] flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Lock className="w-4 h-4 text-[var(--mute)]" />
                <h3 className="text-[14px] font-semibold text-[var(--ink)]">Change Password</h3>
              </div>
              <button
                type="button"
                onClick={() => setShowPass((p) => !p)}
                className="text-[12px] text-[var(--mute)] hover:text-[var(--ink)] inline-flex items-center gap-1 cursor-pointer"
              >
                {showPass ? <EyeOff className="w-3.5 h-3.5" /> : <Eye className="w-3.5 h-3.5" />}
                {showPass ? "Hide" : "Show"}
              </button>
            </div>
            <div className="p-6 space-y-4">
              <div>
                <label htmlFor="cur-pass" className="block text-[12px] font-medium text-[var(--mute)] mb-1.5">
                  Current Password
                </label>
                <input
                  id="cur-pass"
                  type={showPass ? "text" : "password"}
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                  placeholder="Enter current password"
                  className="form-input"
                  required
                />
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label htmlFor="new-pass" className="block text-[12px] font-medium text-[var(--mute)] mb-1.5">
                    New Password
                  </label>
                  <input
                    id="new-pass"
                    type={showPass ? "text" : "password"}
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    placeholder="At least 8 characters"
                    minLength={8}
                    className="form-input"
                    required
                  />
                </div>
                <div>
                  <label htmlFor="conf-pass" className="block text-[12px] font-medium text-[var(--mute)] mb-1.5">
                    Confirm New Password
                  </label>
                  <input
                    id="conf-pass"
                    type={showPass ? "text" : "password"}
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder="Re-enter new password"
                    minLength={8}
                    className="form-input"
                    required
                  />
                </div>
              </div>
              <div className="pt-2 flex justify-end">
                <button type="submit" disabled={changePasswordMutation.isPending} className="btn-primary-sm h-9 px-4">
                  <Lock className="w-3.5 h-3.5" />
                  {changePasswordMutation.isPending ? "Updating..." : "Update Password"}
                </button>
              </div>
            </div>
          </form>

          {/* Organization & Project */}
          <div
            className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
            style={{ boxShadow: "var(--shadow-2)" }}
          >
            <div className="px-6 py-4 border-b border-[var(--hairline)] flex items-center justify-between">
              <h3 className="text-[14px] font-semibold text-[var(--ink)]">Workspace Context</h3>
              <button
                type="button"
                onClick={() => {
                  navigator.clipboard.writeText(`${authUser?.orgSlug || "demo"}/${authUser?.projectSlug || "web-app"}`);
                  setCopiedSlug(true);
                  toast.success("Workspace path copied");
                  setTimeout(() => setCopiedSlug(false), 1800);
                }}
                className="btn-secondary-sm"
              >
                {copiedSlug ? <Check className="w-3.5 h-3.5 text-[var(--success)]" /> : <Copy className="w-3.5 h-3.5" />}
                {copiedSlug ? "Copied" : "Copy Path"}
              </button>
            </div>
            <div className="p-6 grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="text-[12px] font-medium text-[var(--mute)] mb-1.5 flex items-center gap-1.5">
                  <Building className="w-3.5 h-3.5" /> Organization Slug
                </label>
                <input
                  readOnly
                  value={authUser?.orgSlug || "demo"}
                  className="form-input font-mono opacity-80 cursor-not-allowed"
                />
              </div>
              <div>
                <label className="text-[12px] font-medium text-[var(--mute)] mb-1.5 flex items-center gap-1.5">
                  <Briefcase className="w-3.5 h-3.5" /> Active Project Slug
                </label>
                <input
                  readOnly
                  value={authUser?.projectSlug || "web-app"}
                  className="form-input font-mono opacity-80 cursor-not-allowed"
                />
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
