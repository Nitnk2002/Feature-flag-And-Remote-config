"use client";
import { use, useState, useEffect } from "react";
import { motion } from "framer-motion";
import Link from "next/link";
import { ArrowLeft, Edit, Archive, Code2, Target, Trash2, Plus, RotateCcw } from "lucide-react";
import { FlagToggle } from "@/components/flags/FlagToggle";
import { EnvBadge, StatusBadge } from "@/components/shared/Badges";
import { CodeSnippet } from "@/components/shared/CodeSnippet";
import { formatRelativeTime, cn } from "@/lib/utils";
import { toast } from "sonner";
import type { Environment } from "@/types";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch, getAuthUser } from "@/lib/api";
import { LineChart, Line, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts';
import { useUIStore } from "@/store/ui-store";

const actionConfig: Record<string, { label: string; color: string; bg: string }> = {
  flag_created: { label: "Created", color: "text-[var(--green-deep)]", bg: "bg-[var(--green-soft)]" },
  flag_updated: { label: "Updated", color: "text-[var(--blue-deep)]", bg: "bg-[var(--link-bg-soft)]" },
  flag_enabled: { label: "Enabled", color: "text-[var(--green-deep)]", bg: "bg-[var(--green-soft)]" },
  flag_disabled: { label: "Disabled", color: "text-[var(--error-deep)]", bg: "bg-[var(--error-soft)]" },
};

const tabs = ["Overview", "Targeting", "Variations", "Analytics", "History"] as const;
type Tab = (typeof tabs)[number];

const envList: Environment[] = ["development", "staging", "production"];

const sdkSnippets: Record<string, string> = {
  JavaScript: `import { FlagFlow } from '@flagflow/js';

const client = new FlagFlow({ apiKey: 'env_prod_xxx' });
await client.init();

if (client.isEnabled('new-checkout-flow', user)) {
  renderNewCheckout();
}`,
  Python: `from flagflow import FlagFlow

client = FlagFlow(api_key="env_prod_xxx")

if client.is_enabled("new-checkout-flow", user):
    render_new_checkout()`,
  Go: `import "github.com/flagflow/go-sdk"

client := flagflow.NewClient("env_prod_xxx")

if client.IsEnabled("new-checkout-flow", user) {
    renderNewCheckout()
}`,
};

export default function FlagDetailPage({ params }: { params: Promise<{ org: string; project: string; flagId: string }> }) {
  const { flagId, org, project } = use(params);
  const [activeTab, setActiveTab] = useState<Tab>("Overview");
  const [sdkLang, setSdkLang] = useState("JavaScript");
  const [isClient, setIsClient] = useState(false);
  const [ruleEnv, setRuleEnv] = useState<Environment>("production");
  const [isAddingRule, setIsAddingRule] = useState(false);
  const [newRule, setNewRule] = useState({ attribute: "email", operator: "equals", value: "", serve: "true" });
  const [localRollouts, setLocalRollouts] = useState<Record<string, number>>({});

  useEffect(() => { setIsClient(true); }, []);

  const queryClient = useQueryClient();
  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";
  const { activeEnvironment } = useUIStore();
  const base = `/app/${org || "acme"}/${project || "web-app"}`;

  const { data: flag, isLoading } = useQuery({
    queryKey: ["flag", projectId, flagId],
    queryFn: () => apiFetch(`/projects/${projectId}/flags/${flagId}`),
    enabled: !!authUser,
  });

  const { data: auditLogs = [] } = useQuery({
    queryKey: ["auditLogs", projectId],
    queryFn: () => apiFetch(`/projects/${projectId}/audit-logs`),
    enabled: !!authUser && activeTab === "History",
  });

  const { data: versions = [] } = useQuery({
    queryKey: ["flagVersions", projectId, flagId],
    queryFn: () => apiFetch(`/projects/${projectId}/flags/${flagId}/versions`),
    enabled: !!authUser && activeTab === "History",
  });

  const rollbackMutation = useMutation({
    mutationFn: (version: number) =>
      apiFetch(`/projects/${projectId}/flags/${flag.key}/rollback/${version}`, { method: "POST" }),
    onSuccess: (_, version) => {
      queryClient.invalidateQueries({ queryKey: ["flag", projectId, flagId] });
      queryClient.invalidateQueries({ queryKey: ["flagVersions", projectId, flagId] });
      queryClient.invalidateQueries({ queryKey: ["flags", projectId] });
      toast.success(`Rolled back '${flag.key}' to v${version}`);
    },
    onError: (err: any) => toast.error(err.message || "Rollback failed"),
  });

  useEffect(() => {
    if (flag) {
      const initial: Record<string, number> = {};
      flag.environments.forEach((e: any) => { initial[e.environment] = e.rolloutPercentage || 0; });
      setLocalRollouts(initial);
    }
  }, [flag]);

  const flagHistory = auditLogs.filter((l: any) => l.targetType === "flag" && l.targetName === flag?.key);

  const generateAnalyticsData = (total: number) => {
    const data = [];
    let current = Math.max(0, total - 150);
    for (let i = 6; i >= 0; i--) {
      const day = new Date();
      day.setDate(day.getDate() - i);
      const inc = Math.floor((total - current) / (i + 1));
      current += inc;
      if (i === 0) current = total;
      data.push({ date: day.toLocaleDateString('en-US', { month: 'short', day: 'numeric' }), evaluations: current });
    }
    return data;
  };

  const toggleMutation = useMutation({
    mutationFn: async (params: { env: Environment, enabled: boolean }) => {
      const updatedEnv = flag.environments.map((e: any) => 
        e.environment === params.env ? { ...e, enabled: params.enabled } : e
      );
      return apiFetch(`/projects/${projectId}/flags/${flag.key}`, {
        method: "PUT", body: JSON.stringify({ ...flag, environments: updatedEnv })
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["flag", projectId, flagId] });
      queryClient.invalidateQueries({ queryKey: ["flags", projectId] });
    }
  });

  const handleEnvToggle = (env: Environment) => {
    if (!flag) return;
    const envConfig = flag.environments?.find((e: any) => e.environment === env);
    const newVal = !(envConfig?.enabled ?? false);
    toggleMutation.mutate({ env, enabled: newVal }, {
      onSuccess: () => toast.success(`Flag ${newVal ? "enabled" : "disabled"} in ${env}`)
    });
  };

  const handleRolloutChange = (env: Environment, value: number) => {
    if (!flag) return;
    const envConfig = flag.environments?.find((e: any) => e.environment === env);
    if (!envConfig || envConfig.rolloutPercentage === value) return;
    
    const updatedEnv = flag.environments.map((e: any) => 
      e.environment === env ? { ...e, rolloutPercentage: value } : e
    );

    apiFetch(`/projects/${projectId}/flags/${flag.key}`, {
      method: "PUT", body: JSON.stringify({ ...flag, environments: updatedEnv })
    }).then(() => {
      queryClient.invalidateQueries({ queryKey: ["flag", projectId, flagId] });
      toast.success(`Rollout updated to ${value}% in ${env}`);
    });
  };

  const handleAddRule = () => {
    if (!newRule.attribute || !newRule.value) return toast.error("Attribute and value are required");
    const envConfig = flag.environments?.find((e: any) => e.environment === ruleEnv);
    if (!envConfig) return;
    
    const ruleObj = {
      id: Math.random().toString(36).substring(7),
      attribute: newRule.attribute, operator: newRule.operator,
      value: newRule.value, serve: newRule.serve === "true"
    };

    const updatedEnv = flag.environments.map((e: any) => 
      e.environment === ruleEnv ? { ...e, rules: [...(e.rules || []), ruleObj] } : e
    );

    apiFetch(`/projects/${projectId}/flags/${flag.key}`, {
      method: "PUT", body: JSON.stringify({ ...flag, environments: updatedEnv })
    }).then(() => {
      queryClient.invalidateQueries({ queryKey: ["flag", projectId, flagId] });
      setIsAddingRule(false);
      setNewRule({ attribute: "email", operator: "equals", value: "", serve: "true" });
      toast.success("Targeting rule added");
    });
  };

  const handleDeleteRule = (ruleId: string) => {
    const envConfig = flag.environments?.find((e: any) => e.environment === ruleEnv);
    if (!envConfig) return;
    
    const updatedEnv = flag.environments.map((e: any) => 
      e.environment === ruleEnv ? { ...e, rules: (e.rules || []).filter((r: any) => r.id !== ruleId) } : e
    );

    apiFetch(`/projects/${projectId}/flags/${flag.key}`, {
      method: "PUT", body: JSON.stringify({ ...flag, environments: updatedEnv })
    }).then(() => {
      queryClient.invalidateQueries({ queryKey: ["flag", projectId, flagId] });
      toast.success("Rule removed");
    });
  };

  if (!isClient) return null;
  if (isLoading) return <div className="p-8 text-center text-[var(--mute)]">Loading flag...</div>;
  if (!flag) return <div className="p-8 text-center text-[var(--mute)]">Flag not found</div>;

  const isAnyEnabled = flag.environments.some((e: any) => e.enabled);

  return (
    <div className="max-w-5xl mx-auto space-y-6" style={{ fontFamily: "var(--font-sans)" }}>
      {/* Header */}
      <div className="flex items-start justify-between">
        <div>
          <Link href={`${base}/flags`} className="inline-flex items-center gap-1.5 text-[13px] text-[var(--mute)] hover:text-[var(--ink)] mb-3 transition-colors">
            <ArrowLeft className="w-3.5 h-3.5" strokeWidth={1.5} /> Feature Flags
          </Link>
          <div className="flex items-center gap-3">
            <h1 className="text-xl font-bold" style={{ color: "var(--ink)", fontFamily: "var(--font-mono)" }}>{flag.key}</h1>
            <StatusBadge status={isAnyEnabled ? "enabled" : "disabled"} />
          </div>
          <p className="text-[13px] mt-1" style={{ color: "var(--mute)" }}>{flag.description}</p>
        </div>
        <div className="flex items-center gap-2">
          <button className="btn-secondary-sm h-9">
            <Archive className="w-3.5 h-3.5" strokeWidth={1.5} /> Archive
          </button>
          <button className="btn-primary-sm h-9">
            <Edit className="w-3.5 h-3.5" strokeWidth={1.5} /> Edit
          </button>
        </div>
      </div>

      {/* Tabs */}
      <div className="flex gap-2" style={{ borderBottom: "1px solid var(--hairline)" }}>
        {tabs.map((tab) => (
          <button
            key={tab}
            onClick={() => setActiveTab(tab)}
            className={cn(
              "px-4 py-2.5 text-[13px] font-medium transition-colors relative",
              activeTab === tab ? "text-[var(--ink)]" : "text-[var(--mute)] hover:text-[var(--ink)]"
            )}
          >
            {tab}
            {activeTab === tab && (
              <motion.div layoutId="tabLine" className="absolute bottom-[-1px] left-0 right-0 h-[2px]" style={{ background: "var(--ink)" }} />
            )}
          </button>
        ))}
      </div>

      {/* Overview Tab */}
      {activeTab === "Overview" && (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
          {/* Environment Status */}
          <div className="card overflow-hidden">
            <div className="px-5 py-4 border-b border-[var(--hairline)]">
              <h2 className="text-[14px] font-semibold" style={{ color: "var(--ink)" }}>Status by Environment</h2>
            </div>
            <div className="grid grid-cols-3 divide-x divide-[var(--hairline)]">
              {envList.map((env) => {
                const cfg = flag.environments.find((e: any) => e.environment === env);
                return (
                  <div key={env} className={cn("p-5", env === "production" && "bg-[var(--error-soft)]")}>
                    <EnvBadge env={env} className="mb-4" />
                    <div className="flex items-center justify-between mb-4">
                      <span className="text-[12px]" style={{ color: "var(--mute)" }}>Enabled</span>
                      <FlagToggle
                        enabled={cfg?.enabled ?? false} environment={env} size="sm"
                        loading={toggleMutation.isPending && toggleMutation.variables?.env === env}
                        onToggle={() => handleEnvToggle(env)}
                      />
                    </div>
                    <div className="space-y-2">
                      <div className="flex items-center justify-between">
                        <span className="text-[12px]" style={{ color: "var(--mute)" }}>Rollout</span>
                        <span className="text-[12px] font-semibold" style={{ color: "var(--ink)" }}>{localRollouts[env] ?? cfg?.rolloutPercentage ?? 0}%</span>
                      </div>
                      <div className="relative h-4 flex items-center group">
                        <input 
                          type="range" min="0" max="100" 
                          value={localRollouts[env] ?? cfg?.rolloutPercentage ?? 0}
                          onChange={(e) => setLocalRollouts({ ...localRollouts, [env]: parseInt(e.target.value) })}
                          onMouseUp={(e) => handleRolloutChange(env, parseInt((e.target as HTMLInputElement).value))}
                          className="w-full absolute inset-0 opacity-0 cursor-pointer z-10"
                        />
                        <div className="w-full h-1.5 rounded-full overflow-hidden pointer-events-none transition-all group-hover:h-2" style={{ background: "var(--hairline)" }}>
                          <div className="h-full rounded-full transition-all" style={{ width: `${localRollouts[env] ?? cfg?.rolloutPercentage ?? 0}%`, background: "var(--ink)" }} />
                        </div>
                      </div>
                    </div>
                    {env === "production" && (
                      <div className="mt-4 px-2.5 py-1.5 rounded" style={{ background: "var(--canvas)", border: "1px solid var(--error-soft)" }}>
                        <span className="text-[11px] font-medium" style={{ color: "var(--error)" }}>⚠ Production environment</span>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>

          {/* SDK Snippet */}
          <div className="card overflow-hidden">
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--hairline)]">
              <div className="flex items-center gap-2">
                <Code2 className="w-4 h-4" style={{ color: "var(--mute)" }} strokeWidth={1.5} />
                <h2 className="text-[14px] font-semibold" style={{ color: "var(--ink)" }}>SDK Code Snippet</h2>
              </div>
              <div className="flex gap-1 bg-[var(--canvas-soft-2)] p-1 rounded-md">
                {Object.keys(sdkSnippets).map((lang) => (
                  <button
                    key={lang} onClick={() => setSdkLang(lang)}
                    className={cn(
                      "px-3 py-1 rounded text-[12px] font-medium transition-colors",
                      sdkLang === lang ? "bg-[var(--canvas)] shadow-sm" : "text-[var(--mute)] hover:text-[var(--ink)]"
                    )}
                    style={sdkLang === lang ? { color: "var(--ink)" } : {}}
                  >
                    {lang}
                  </button>
                ))}
              </div>
            </div>
            <div className="p-5">
              <CodeSnippet code={sdkSnippets[sdkLang]} language={sdkLang.toLowerCase()} />
            </div>
          </div>

          {/* Meta */}
          <div className="grid grid-cols-2 gap-4">
            {[
              { label: "Created by", value: flag.createdBy },
              { label: "Last updated by", value: flag.updatedBy },
              { label: "Created", value: new Date(flag.createdAt).toLocaleDateString() },
              { label: "Last updated", value: formatRelativeTime(flag.updatedAt) },
              { label: "Total evaluations", value: flag.evaluations.toLocaleString() },
              { label: "Tags", value: flag.tags.join(", ") || "None" },
            ].map((item) => (
              <div key={item.label} className="card px-5 py-4">
                <div className="text-[12px] mb-1" style={{ color: "var(--mute)" }}>{item.label}</div>
                <div className="text-[14px] font-medium" style={{ color: "var(--ink)" }}>{item.value}</div>
              </div>
            ))}
          </div>
        </motion.div>
      )}

      {/* Targeting Tab */}
      {activeTab === "Targeting" && (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-4">
          <div className="flex gap-2">
            {envList.map(env => (
               <button 
                 key={env} 
                 onClick={() => { setRuleEnv(env); setIsAddingRule(false); }} 
                 className={cn("px-4 py-2 rounded-lg text-[13px] border flex items-center transition-colors font-medium", ruleEnv === env ? "bg-[var(--canvas)] border-[var(--hairline)]" : "border-transparent hover:bg-[var(--canvas-soft-2)]")}
                 style={ruleEnv === env ? { color: "var(--ink)", boxShadow: "var(--shadow-2)" } : { color: "var(--mute)" }}
               >
                 <EnvBadge env={env} size="sm" className="mr-2" />
                 <span className="capitalize">{env}</span>
               </button>
            ))}
          </div>

          <div className="card overflow-hidden mt-4">
            <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--hairline)]">
              <div className="flex items-center gap-2">
                <Target className="w-4 h-4" strokeWidth={1.5} style={{ color: "var(--mute)" }} />
                <h2 className="text-[14px] font-semibold capitalize" style={{ color: "var(--ink)" }}>Targeting Rules · {ruleEnv}</h2>
              </div>
              {!isAddingRule && (
                <button onClick={() => setIsAddingRule(true)} className="btn-secondary-sm h-8 text-[12px]">
                  <Plus className="w-3.5 h-3.5" strokeWidth={1.5} /> Add Rule
                </button>
              )}
            </div>
            <div className="p-5 space-y-3">
              {flag.environments.find((e: any) => e.environment === ruleEnv)?.rules.map((rule: any) => (
                <div key={rule.id} className="flex items-center gap-3 p-3 rounded" style={{ background: "var(--canvas-soft-2)", border: "1px solid var(--hairline)" }}>
                  <span className="text-[11px] font-medium w-6" style={{ color: "var(--mute)" }}>IF</span>
                  <code className="text-[13px] font-mono" style={{ color: "var(--ink)" }}>{rule.attribute}</code>
                  <span className="text-[11px] px-2 py-0.5 rounded" style={{ background: "var(--hairline)", color: "var(--mute)" }}>{rule.operator}</span>
                  <code className="text-[13px] font-mono" style={{ color: "var(--link)" }}>"{rule.value}"</code>
                  <span className="text-[11px] font-medium ml-auto" style={{ color: "var(--mute)" }}>THEN</span>
                  <span className="px-2 py-0.5 rounded text-[11px] font-medium" style={{ background: "var(--ink)", color: "var(--canvas)" }}>
                    {String(rule.serve)}
                  </span>
                  <button onClick={() => handleDeleteRule(rule.id)} className="p-1.5 rounded transition-colors" style={{ color: "var(--mute)" }} onMouseEnter={e => { (e.currentTarget as HTMLButtonElement).style.background = "var(--error-soft)"; (e.currentTarget as HTMLButtonElement).style.color = "var(--error)"; }} onMouseLeave={e => { (e.currentTarget as HTMLButtonElement).style.background = "transparent"; (e.currentTarget as HTMLButtonElement).style.color = "var(--mute)"; }}>
                    <Trash2 className="w-3.5 h-3.5" strokeWidth={1.5} />
                  </button>
                </div>
              ))}
              
              {isAddingRule && (
                <div className="p-4 rounded-lg space-y-4" style={{ background: "var(--canvas-soft)", border: "1px solid var(--hairline)" }}>
                  <div className="flex items-center gap-3">
                    <span className="text-[11px] font-medium w-6" style={{ color: "var(--mute)" }}>IF</span>
                    <input value={newRule.attribute} onChange={e => setNewRule({...newRule, attribute: e.target.value})} className="form-input-sm w-32" placeholder="email" style={{ fontFamily: "var(--font-mono)" }} />
                    <select value={newRule.operator} onChange={e => setNewRule({...newRule, operator: e.target.value})} className="form-input-sm w-32">
                      <option value="equals">equals</option>
                      <option value="not_equals">not equals</option>
                      <option value="contains">contains</option>
                      <option value="in">in</option>
                    </select>
                    <input value={newRule.value} onChange={e => setNewRule({...newRule, value: e.target.value})} className="form-input-sm flex-1" placeholder="e.g. user@example.com" />
                  </div>
                  <div className="flex items-center gap-3">
                    <span className="text-[11px] font-medium w-6" style={{ color: "var(--mute)" }}>THEN</span>
                    <select value={newRule.serve} onChange={e => setNewRule({...newRule, serve: e.target.value})} className="form-input-sm w-32">
                      <option value="true">Serve true</option>
                      <option value="false">Serve false</option>
                    </select>
                    <div className="ml-auto flex gap-2">
                      <button onClick={() => setIsAddingRule(false)} className="btn-secondary-sm">Cancel</button>
                      <button onClick={handleAddRule} className="btn-primary-sm">Save Rule</button>
                    </div>
                  </div>
                </div>
              )}

              {(flag.environments.find((e: any) => e.environment === ruleEnv)?.rules.length ?? 0) === 0 && !isAddingRule && (
                <p className="text-[13px] text-center py-8" style={{ color: "var(--mute)" }}>No targeting rules configured for {ruleEnv}.</p>
              )}
              
              <div className="p-3 rounded flex items-center gap-3 mt-4" style={{ background: "var(--canvas-soft)", border: "1px dashed var(--hairline)" }}>
                <span className="text-[11px] font-medium" style={{ color: "var(--mute)" }}>DEFAULT</span>
                <span className="text-[13px]" style={{ color: "var(--body)" }}>Serve based on rollout percentage ({flag.environments.find((e: any)=>e.environment===ruleEnv)?.rolloutPercentage}%)</span>
              </div>
            </div>
          </div>
        </motion.div>
      )}

      {/* Variations Tab */}
      {activeTab === "Variations" && (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-4">
          <div className="card overflow-hidden">
            <div className="px-5 py-4 border-b border-[var(--hairline)]">
              <h2 className="text-[14px] font-semibold" style={{ color: "var(--ink)" }}>Flag Variations</h2>
              <p className="text-[12px] mt-1" style={{ color: "var(--mute)" }}>This flag returns a {flag.type} value.</p>
            </div>
            <div className="p-5 space-y-3">
              {flag.type === "boolean" ? (
                <>
                  <div className="flex items-center justify-between p-4 rounded-lg" style={{ background: "var(--canvas-soft)", border: "1px solid var(--hairline)" }}>
                    <div>
                      <span className="text-[14px] font-semibold font-mono" style={{ color: "var(--ink)" }}>true</span>
                      <p className="text-[12px] mt-1" style={{ color: "var(--mute)" }}>Default enabled variation</p>
                    </div>
                    <span className="px-2 py-1 rounded text-[11px]" style={{ background: "var(--canvas-soft-2)", color: "var(--body)" }}>Boolean</span>
                  </div>
                  <div className="flex items-center justify-between p-4 rounded-lg" style={{ background: "var(--canvas-soft)", border: "1px solid var(--hairline)" }}>
                    <div>
                      <span className="text-[14px] font-semibold font-mono" style={{ color: "var(--ink)" }}>false</span>
                      <p className="text-[12px] mt-1" style={{ color: "var(--mute)" }}>Default disabled variation</p>
                    </div>
                    <span className="px-2 py-1 rounded text-[11px]" style={{ background: "var(--canvas-soft-2)", color: "var(--body)" }}>Boolean</span>
                  </div>
                </>
              ) : (
                <div className="text-[13px] text-center py-8" style={{ color: "var(--mute)" }}>Multivariate flags support coming soon</div>
              )}
            </div>
          </div>
        </motion.div>
      )}

      {/* Analytics Tab */}
      {activeTab === "Analytics" && (() => {
        const envData = flag.environments?.find((e: any) => e.environment === activeEnvironment);
        const evals = envData?.evaluations || flag.evaluations || 0;
        return (
          <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-4">
            <div className="grid grid-cols-3 gap-4">
              <div className="card p-5">
                <div className="text-[12px] mb-1.5" style={{ color: "var(--mute)" }}>Total Evaluations ({activeEnvironment})</div>
                <div className="text-[24px] font-semibold" style={{ color: "var(--ink)", letterSpacing: "-0.02em" }}>{evals.toLocaleString()}</div>
              </div>
              <div className="card p-5">
                <div className="text-[12px] mb-1.5" style={{ color: "var(--mute)" }}>Unique Users (7d)</div>
                <div className="text-[24px] font-semibold" style={{ color: "var(--ink)", letterSpacing: "-0.02em" }}>{Math.floor(evals * 0.4).toLocaleString()}</div>
              </div>
              <div className="card p-5">
                <div className="text-[12px] mb-1.5" style={{ color: "var(--mute)" }}>Error Rate</div>
                <div className="text-[24px] font-semibold" style={{ color: "var(--ink)", letterSpacing: "-0.02em" }}>0.00%</div>
              </div>
            </div>
            <div className="card p-6 h-[350px]">
              <h3 className="text-[14px] font-semibold mb-6" style={{ color: "var(--ink)" }}>Evaluations over time for {activeEnvironment} (7 days)</h3>
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={generateAnalyticsData(evals)} margin={{ top: 5, right: 20, left: 0, bottom: 20 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="var(--hairline)" vertical={false} />
                <XAxis dataKey="date" stroke="var(--mute)" fontSize={12} tickLine={false} axisLine={false} dy={10} />
                <YAxis stroke="var(--mute)" fontSize={12} tickLine={false} axisLine={false} dx={-10} />
                <Tooltip 
                  contentStyle={{ backgroundColor: 'var(--canvas)', border: '1px solid var(--hairline)', borderRadius: 'var(--radius-md)', boxShadow: 'var(--shadow-5)' }}
                  itemStyle={{ color: 'var(--ink)' }}
                />
                <Line type="monotone" dataKey="evaluations" stroke="var(--ink)" strokeWidth={2} dot={{ fill: 'var(--canvas)', stroke: 'var(--ink)', strokeWidth: 2, r: 4 }} activeDot={{ r: 6, fill: "var(--ink)" }} />
              </LineChart>
            </ResponsiveContainer>
          </div>
        </motion.div>
        );
      })()}

      {/* History Tab */}
      {activeTab === "History" && (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-4">
          {/* Version Snapshots & 1-Click Rollback */}
          <div className="card overflow-hidden">
            <div className="px-5 py-4 border-b border-[var(--hairline)] flex justify-between items-center">
              <h2 className="text-[14px] font-semibold" style={{ color: "var(--ink)" }}>
                Version Snapshots & 1-Click Rollback
              </h2>
              <span className="text-[11px] font-mono" style={{ color: "var(--mute)" }}>
                {versions.length} snapshot(s)
              </span>
            </div>
            <div>
              {versions.length === 0 ? (
                <div className="text-[13px] text-center py-8" style={{ color: "var(--mute)" }}>
                  No version snapshots recorded yet. Edit this flag to create v1.
                </div>
              ) : (
                versions.map((v: any, idx: number) => (
                  <div
                    key={v.id || v.version}
                    className="px-5 py-3.5 flex items-center justify-between gap-4"
                    style={{ borderBottom: idx < versions.length - 1 ? "1px solid var(--hairline)" : "none" }}
                  >
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="px-2 py-0.5 rounded text-[11px] font-mono font-semibold bg-[var(--link-bg-soft)] text-[var(--link-deep)] border border-[var(--link-border)]">
                          v{v.version}
                        </span>
                        <span className="text-[13px] font-medium" style={{ color: "var(--ink)" }}>
                          {v.changeSummary || "Flag updated"}
                        </span>
                      </div>
                      <div className="text-[11px] mt-0.5" style={{ color: "var(--mute)" }}>
                        by {v.changedBy || "system"} · {v.createdAt ? formatRelativeTime(new Date(v.createdAt)) : ""}
                      </div>
                    </div>
                    {idx > 0 && (
                      <button
                        type="button"
                        disabled={rollbackMutation.isPending}
                        onClick={() => {
                          if (confirm(`Roll back '${flag.key}' to v${v.version}?`)) {
                            rollbackMutation.mutate(v.version);
                          }
                        }}
                        className="btn-secondary-sm"
                      >
                        <RotateCcw className="w-3.5 h-3.5" /> Rollback to v{v.version}
                      </button>
                    )}
                    {idx === 0 && (
                      <span className="text-[11px] font-mono text-[var(--success-deep)]">Current</span>
                    )}
                  </div>
                ))
              )}
            </div>
          </div>

          <div className="card overflow-hidden">
            <div className="px-5 py-4 border-b border-[var(--hairline)] flex justify-between items-center">
              <h2 className="text-[14px] font-semibold" style={{ color: "var(--ink)" }}>Flag History</h2>
              <Link href={`${base}/audit-logs`}>
                <button className="text-[12px] hover:underline" style={{ color: "var(--mute)" }}>View global audit logs</button>
              </Link>
            </div>
            <div className="p-0">
              {flagHistory.length === 0 ? (
                <div className="text-[13px] text-center py-10" style={{ color: "var(--mute)" }}>No history found for this flag.</div>
              ) : (
                <div>
                  {flagHistory.map((log: any, i: number) => {
                    const cfg = actionConfig[log.action] || { label: log.action, color: "text-[var(--mute)]", bg: "bg-[var(--canvas-soft-2)]" };
                    return (
                      <div key={log.id} className="p-5 flex gap-4 transition-colors" style={{ borderBottom: i < flagHistory.length - 1 ? "1px solid var(--hairline)" : "none" }} onMouseEnter={e => (e.currentTarget as HTMLDivElement).style.background = "var(--canvas-soft)"} onMouseLeave={e => (e.currentTarget as HTMLDivElement).style.background = "transparent"}>
                        <div className="w-8 h-8 rounded-full flex items-center justify-center shrink-0 text-[12px] font-medium shadow-sm mt-0.5" style={{ background: "var(--canvas-soft)", border: "1px solid var(--hairline)", color: "var(--ink)" }}>
                          {log.actorName ? log.actorName.charAt(0) : "U"}
                        </div>
                        <div className="flex-1 min-w-0">
                          <div className="flex items-center gap-2 mb-1.5">
                            <span className="text-[13px] font-medium" style={{ color: "var(--ink)" }}>{log.actorName}</span>
                            <span className={cn("px-2 py-0.5 rounded text-[10px] font-medium", cfg.bg, cfg.color)}>
                              {cfg.label}
                            </span>
                          </div>
                          <div className="text-[11px] flex items-center gap-2" style={{ color: "var(--mute)" }}>
                            {formatRelativeTime(new Date(log.timestamp || log.createdAt))}
                            {log.environment && (
                              <>
                                <span>·</span>
                                <EnvBadge env={log.environment} size="sm" />
                              </>
                            )}
                          </div>
                          {log.changes && log.changes.length > 0 && (
                            <div className="mt-3 flex flex-wrap gap-2">
                              {log.changes.map((change: any, j: number) => (
                                <div key={j} className="flex items-center gap-1.5 px-2 py-1 rounded text-[11px]" style={{ background: "var(--canvas)", border: "1px solid var(--hairline)" }}>
                                  <span style={{ color: "var(--mute)" }}>{change.field}:</span>
                                  <code style={{ color: "var(--error-deep)" }}>{change.from}</code>
                                  <span style={{ color: "var(--mute)" }}>→</span>
                                  <code style={{ color: "var(--green-deep)" }}>{change.to}</code>
                                </div>
                              ))}
                            </div>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>
        </motion.div>
      )}
    </div>
  );
}
