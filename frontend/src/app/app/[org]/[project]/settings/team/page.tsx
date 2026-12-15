"use client";
import { useState, useEffect } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { Users, Plus, Shield, Mail, Trash2, X, Copy, Check, Clock } from "lucide-react";
import { apiFetch, getAuthUser } from "@/lib/api";
import { toast } from "sonner";

const ROLES = ["OWNER", "ADMIN", "EDITOR", "VIEWER"] as const;

export default function TeamPage() {
  const queryClient = useQueryClient();
  const [isClient, setIsClient] = useState(false);
  const [authUser, setAuthUser] = useState<any>(null);
  const [showInviteModal, setShowInviteModal] = useState(false);
  const [inviteEmail, setInviteEmail] = useState("");
  const [inviteRole, setInviteRole] = useState("EDITOR");
  const [createdInviteToken, setCreatedInviteToken] = useState<string | null>(null);
  const [copiedToken, setCopiedToken] = useState(false);

  useEffect(() => {
    setIsClient(true);
    setAuthUser(getAuthUser());
  }, []);

  const projectId = authUser?.projectId || "default";

  const { data: team, isLoading } = useQuery({
    queryKey: ["team", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/team`),
    enabled: !!authUser?.projectId,
  });

  const inviteMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/projects/${projectId}/team/invite`, {
        method: "POST",
        body: JSON.stringify({ email: inviteEmail.trim(), role: inviteRole.toLowerCase() }),
      }),
    onSuccess: (res: any) => {
      queryClient.invalidateQueries({ queryKey: ["team", projectId] });
      setCreatedInviteToken(res.inviteToken || null);
      toast.success(`Invitation sent to ${res.email}`);
    },
    onError: (err: any) => toast.error(err.message || "Failed to send invitation"),
  });

  const updateRoleMutation = useMutation({
    mutationFn: ({ userId, role }: { userId: string; role: string }) =>
      apiFetch(`/projects/${projectId}/team/members/${userId}/role`, {
        method: "PUT",
        body: JSON.stringify({ role: role.toLowerCase() }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["team", projectId] });
      toast.success("Member role updated");
    },
    onError: (err: any) => toast.error(err.message || "Failed to update role"),
  });

  const removeMemberMutation = useMutation({
    mutationFn: (userId: string) =>
      apiFetch(`/projects/${projectId}/team/members/${userId}`, { method: "DELETE" }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["team", projectId] });
      toast.success("Member removed");
    },
    onError: (err: any) => toast.error(err.message || "Failed to remove member"),
  });

  const revokeInviteMutation = useMutation({
    mutationFn: (invitationId: string) =>
      apiFetch(`/projects/${projectId}/team/invitations/${invitationId}`, { method: "DELETE" }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["team", projectId] });
      toast.success("Invitation revoked");
    },
    onError: (err: any) => toast.error(err.message || "Failed to revoke invitation"),
  });

  if (!isClient) return null;

  const members = team?.members || [];
  const invitations = (team?.invitations || []).filter((i: any) => i.status === "PENDING");
  const currentRole = team?.currentUserRole || "VIEWER";
  const canManage = currentRole === "OWNER" || currentRole === "ADMIN";

  return (
    <div className="max-w-5xl mx-auto space-y-6 pb-12" style={{ fontFamily: "var(--font-sans)" }}>
      <div className="flex items-center justify-between flex-wrap gap-3">
        <div>
          <h1 className="display-sm text-[var(--ink)]">Team & Access Control (RBAC)</h1>
          <p className="body-sm text-[var(--mute)] mt-0.5">
            Your role: <strong className="text-[var(--ink)]">{currentRole}</strong> ·{" "}
            {canManage
              ? "You can invite members, assign roles, and manage access."
              : "Read-only access. Contact an Admin or Owner to invite members."}
          </p>
        </div>
        {canManage && (
          <button
            type="button"
            onClick={() => {
              setCreatedInviteToken(null);
              setInviteEmail("");
              setShowInviteModal(true);
            }}
            className="btn-primary-sm h-9 px-4"
          >
            <Plus className="w-4 h-4" /> Invite Member
          </button>
        )}
      </div>

      {/* Members Table */}
      <div className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden" style={{ boxShadow: "var(--shadow-2)" }}>
        <div className="grid grid-cols-[2.5fr_1.2fr_1fr_70px] gap-4 px-6 py-3 border-b border-[var(--hairline)] bg-[var(--canvas-soft)]">
          <div className="caption-mono text-[var(--mute)]">Member</div>
          <div className="caption-mono text-[var(--mute)]">Role</div>
          <div className="caption-mono text-[var(--mute)]">Status</div>
          <div />
        </div>

        {isLoading ? (
          <div className="py-10 text-center text-sm text-[var(--mute)]">Loading team members...</div>
        ) : (
          <div className="divide-y divide-[var(--hairline)]">
            {members.map((member: any) => {
              const isSelf = member.id === team?.currentUserId;
              return (
                <div
                  key={member.id}
                  className="grid grid-cols-[2.5fr_1.2fr_1fr_70px] gap-4 px-6 py-4 items-center hover:bg-[var(--canvas-soft)] transition-colors"
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <div className="w-9 h-9 rounded-full bg-[var(--ink)] flex items-center justify-center flex-shrink-0 text-[var(--on-primary)] text-xs font-bold uppercase">
                      {(member.name || member.email || "U").charAt(0)}
                    </div>
                    <div className="min-w-0">
                      <div className="text-sm font-medium text-[var(--ink)] truncate">
                        {member.name || "User"} {isSelf && <span className="text-[11px] text-[var(--mute)]">(You)</span>}
                      </div>
                      <div className="text-xs text-[var(--mute)] truncate flex items-center gap-1 mt-0.5">
                        <Mail className="w-3 h-3" /> {member.email}
                      </div>
                    </div>
                  </div>

                  <div>
                    {canManage && !isSelf && member.role !== "OWNER" ? (
                      <select
                        value={member.role}
                        onChange={(e) => updateRoleMutation.mutate({ userId: member.id, role: e.target.value })}
                        className="form-input-sm text-xs font-medium cursor-pointer"
                      >
                        {ROLES.filter((r) => r !== "OWNER" || currentRole === "OWNER").map((r) => (
                          <option key={r} value={r}>{r}</option>
                        ))}
                      </select>
                    ) : (
                      <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md bg-[var(--canvas-soft-2)] border border-[var(--hairline)] text-xs font-medium text-[var(--ink)]">
                        {member.role === "OWNER" && <Shield className="w-3 h-3 text-[var(--warning)]" />}
                        {member.role}
                      </span>
                    )}
                  </div>

                  <div>
                    <span className="inline-flex items-center gap-1.5 text-xs font-medium text-[var(--success-deep)]">
                      <span className="w-1.5 h-1.5 rounded-full bg-[var(--success)]" /> Active
                    </span>
                  </div>

                  <div className="flex justify-end">
                    {canManage && !isSelf && member.role !== "OWNER" && (
                      <button
                        type="button"
                        onClick={() => {
                          if (confirm(`Remove ${member.email} from this organization?`)) {
                            removeMemberMutation.mutate(member.id);
                          }
                        }}
                        className="p-2 rounded-md text-[var(--mute)] hover:bg-[var(--error-soft)] hover:text-[var(--error)] transition-colors cursor-pointer"
                        title="Remove member"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Pending Invitations */}
      {invitations.length > 0 && (
        <div className="rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden" style={{ boxShadow: "var(--shadow-2)" }}>
          <div className="px-6 py-3.5 border-b border-[var(--hairline)] bg-[var(--canvas-soft)] flex items-center gap-2">
            <Clock className="w-4 h-4 text-[var(--mute)]" />
            <h2 className="text-[13px] font-semibold text-[var(--ink)]">Pending Invitations ({invitations.length})</h2>
          </div>
          <div className="divide-y divide-[var(--hairline)]">
            {invitations.map((inv: any) => (
              <div key={inv.id} className="flex items-center justify-between gap-4 px-6 py-3.5">
                <div>
                  <div className="text-sm font-medium text-[var(--ink)]">{inv.email}</div>
                  <div className="text-xs text-[var(--mute)]">
                    Invited as <strong className="text-[var(--ink)]">{inv.role}</strong> by {inv.invitedBy}
                  </div>
                </div>
                {canManage && (
                  <button
                    type="button"
                    onClick={() => revokeInviteMutation.mutate(inv.id)}
                    className="btn-secondary-sm text-[var(--error-deep)]"
                  >
                    Revoke
                  </button>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Invite Modal */}
      {showInviteModal && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/50 backdrop-blur-[2px]"
          onClick={() => setShowInviteModal(false)}
        >
          <div
            className="w-full max-w-md rounded-xl border border-[var(--hairline)] bg-[var(--canvas)] overflow-hidden"
            style={{ boxShadow: "var(--shadow-5)" }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--hairline)]">
              <h3 className="text-[15px] font-semibold text-[var(--ink)]">
                {createdInviteToken ? "Invitation Created" : "Invite Team Member"}
              </h3>
              <button type="button" onClick={() => setShowInviteModal(false)} className="p-1 rounded text-[var(--mute)] hover:text-[var(--ink)] cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>

            {createdInviteToken ? (
              <div className="p-5 space-y-4">
                <p className="text-[13px] text-[var(--body)]">
                  Share this one-time invitation token with <strong>{inviteEmail}</strong> (valid for 7 days):
                </p>
                <div className="p-3 rounded-lg bg-[var(--canvas-soft)] border border-[var(--hairline)] font-mono text-xs break-all text-[var(--ink)]">
                  {createdInviteToken}
                </div>
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      navigator.clipboard.writeText(createdInviteToken);
                      setCopiedToken(true);
                      toast.success("Invite token copied");
                      setTimeout(() => setCopiedToken(false), 1800);
                    }}
                    className="btn-primary-sm h-9 px-4"
                  >
                    {copiedToken ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                    {copiedToken ? "Copied" : "Copy Token"}
                  </button>
                  <button type="button" onClick={() => setShowInviteModal(false)} className="btn-secondary-sm h-9 px-4">
                    Done
                  </button>
                </div>
              </div>
            ) : (
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  inviteMutation.mutate();
                }}
                className="p-5 space-y-4"
              >
                <div>
                  <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Email Address</label>
                  <input
                    type="email"
                    value={inviteEmail}
                    onChange={(e) => setInviteEmail(e.target.value)}
                    placeholder="teammate@company.dev"
                    className="form-input"
                    required
                  />
                </div>
                <div>
                  <label className="block text-[12px] font-medium text-[var(--ink)] mb-1">Role</label>
                  <select value={inviteRole} onChange={(e) => setInviteRole(e.target.value)} className="form-input">
                    <option value="ADMIN">ADMIN — Full access incl. prod & API keys</option>
                    <option value="EDITOR">EDITOR — Toggle dev/staging flags & configs</option>
                    <option value="VIEWER">VIEWER — Read-only access</option>
                  </select>
                </div>
                <div className="pt-3 border-t border-[var(--hairline)] flex justify-end gap-2">
                  <button type="button" onClick={() => setShowInviteModal(false)} className="btn-secondary-sm h-9 px-4">
                    Cancel
                  </button>
                  <button type="submit" disabled={inviteMutation.isPending} className="btn-primary-sm h-9 px-4">
                    {inviteMutation.isPending ? "Sending..." : "Send Invitation"}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
