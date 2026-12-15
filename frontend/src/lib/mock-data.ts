import type {
  FeatureFlag,
  RemoteConfig,
  AuditLog,
  ApiKey,
  SdkConnection,
  DashboardStats,
  FlagAnalytics,
  EvaluationDataPoint,
} from "@/types";

// ─── Stats ────────────────────────────────────────────────────────────────────

export const mockStats: DashboardStats = {
  totalFlags: 24,
  activeFlags: 18,
  totalConfigs: 12,
  evaluationsToday: 2_430_000,
  connectedSdks: 5,
  teamMembers: 8,
};

// ─── Feature Flags ────────────────────────────────────────────────────────────

export const mockFlags: FeatureFlag[] = [
  {
    id: "flag-1",
    key: "new-checkout-flow",
    name: "New Checkout Flow",
    description: "Redesigned checkout experience with one-click payment",
    type: "boolean",
    status: "enabled",
    tags: ["checkout", "payments", "ui"],
    evaluations: 142_830,
    createdBy: "Nitin Kumar",
    updatedBy: "Priya Sharma",
    createdAt: "2024-01-15T10:00:00Z",
    updatedAt: new Date(Date.now() - 2 * 60 * 1000).toISOString(),
    environments: [
      { environment: "development", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "staging", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "production", enabled: true, rolloutPercentage: 85, rules: [
        { id: "r1", attribute: "user.plan", operator: "equals", value: "premium", serve: true },
        { id: "r2", attribute: "user.country", operator: "in", value: "IN,US,UK", serve: true },
      ], targetedUserIds: [] },
    ],
  },
  {
    id: "flag-2",
    key: "ai-search-v2",
    name: "AI Search V2",
    description: "LLM-powered semantic search across all content",
    type: "boolean",
    status: "partial",
    tags: ["ai", "search", "beta"],
    evaluations: 8_200,
    createdBy: "Rahul Singh",
    updatedBy: "Rahul Singh",
    createdAt: "2024-02-20T14:00:00Z",
    updatedAt: new Date(Date.now() - 3 * 60 * 60 * 1000).toISOString(),
    environments: [
      { environment: "development", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "staging", enabled: false, rolloutPercentage: 0, rules: [], targetedUserIds: [] },
      { environment: "production", enabled: true, rolloutPercentage: 5, rules: [], targetedUserIds: ["user-001", "user-002", "user-003"] },
    ],
  },
  {
    id: "flag-3",
    key: "dark-mode-beta",
    name: "Dark Mode Beta",
    description: "System-wide dark theme for all users",
    type: "boolean",
    status: "enabled",
    tags: ["ui", "theming"],
    evaluations: 98_400,
    createdBy: "Ananya Reddy",
    updatedBy: "Ananya Reddy",
    createdAt: "2024-02-01T09:00:00Z",
    updatedAt: new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString(),
    environments: [
      { environment: "development", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "staging", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "production", enabled: true, rolloutPercentage: 25, rules: [], targetedUserIds: [] },
    ],
  },
  {
    id: "flag-4",
    key: "social-login",
    name: "Social Login",
    description: "OAuth login with GitHub, Google, and Apple",
    type: "boolean",
    status: "enabled",
    tags: ["auth", "oauth"],
    evaluations: 55_000,
    createdBy: "Nitin Kumar",
    updatedBy: "Nitin Kumar",
    createdAt: "2024-01-08T08:00:00Z",
    updatedAt: new Date(Date.now() - 2 * 24 * 60 * 60 * 1000).toISOString(),
    environments: [
      { environment: "development", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "staging", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "production", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
    ],
  },
  {
    id: "flag-5",
    key: "ab-pricing-test",
    name: "A/B Pricing Test",
    description: "Testing two pricing page variants for conversion",
    type: "string",
    status: "partial",
    tags: ["ab-test", "pricing", "growth"],
    evaluations: 24_100,
    createdBy: "Priya Sharma",
    updatedBy: "Priya Sharma",
    createdAt: "2024-03-10T11:00:00Z",
    updatedAt: new Date(Date.now() - 5 * 24 * 60 * 60 * 1000).toISOString(),
    environments: [
      { environment: "development", enabled: false, rolloutPercentage: 0, rules: [], targetedUserIds: [] },
      { environment: "staging", enabled: true, rolloutPercentage: 50, rules: [], targetedUserIds: [] },
      { environment: "production", enabled: true, rolloutPercentage: 50, rules: [], targetedUserIds: [] },
    ],
  },
  {
    id: "flag-6",
    key: "notification-center",
    name: "Notification Center",
    description: "Unified notification panel with real-time alerts",
    type: "boolean",
    status: "disabled",
    tags: ["notifications", "ui"],
    evaluations: 0,
    createdBy: "Rahul Singh",
    updatedBy: "Rahul Singh",
    createdAt: "2024-03-20T15:00:00Z",
    updatedAt: new Date(Date.now() - 7 * 24 * 60 * 60 * 1000).toISOString(),
    environments: [
      { environment: "development", enabled: true, rolloutPercentage: 100, rules: [], targetedUserIds: [] },
      { environment: "staging", enabled: false, rolloutPercentage: 0, rules: [], targetedUserIds: [] },
      { environment: "production", enabled: false, rolloutPercentage: 0, rules: [], targetedUserIds: [] },
    ],
  },
];

// ─── Remote Configs ───────────────────────────────────────────────────────────

export const mockConfigs: RemoteConfig[] = [
  {
    id: "cfg-1",
    key: "max_upload_size_mb",
    description: "Maximum file upload size in megabytes",
    valueType: "number",
    environments: [
      { environment: "development", value: 100 },
      { environment: "staging", value: 50 },
      { environment: "production", value: 50 },
    ],
    createdBy: "Nitin Kumar",
    updatedBy: "Nitin Kumar",
    createdAt: "2024-01-10T10:00:00Z",
    updatedAt: new Date(Date.now() - 60 * 60 * 1000).toISOString(),
  },
  {
    id: "cfg-2",
    key: "welcome_banner_text",
    description: "Hero banner copy shown on the homepage",
    valueType: "string",
    environments: [
      { environment: "development", value: "[DEV] Welcome to FlagFlow!" },
      { environment: "staging", value: "[STAGING] Welcome to FlagFlow!" },
      { environment: "production", value: "Ship fearlessly. Control everything." },
    ],
    createdBy: "Priya Sharma",
    updatedBy: "Priya Sharma",
    createdAt: "2024-01-15T12:00:00Z",
    updatedAt: new Date(Date.now() - 26 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "cfg-3",
    key: "feature_pricing_v2",
    description: "Pricing configuration for v2 pricing page",
    valueType: "json",
    environments: [
      { environment: "development", value: { hobby: 0, pro: 49, enterprise: "custom" } },
      { environment: "staging", value: { hobby: 0, pro: 49, enterprise: "custom" } },
      { environment: "production", value: { hobby: 0, pro: 49, enterprise: "custom" } },
    ],
    createdBy: "Nitin Kumar",
    updatedBy: "Nitin Kumar",
    createdAt: "2024-02-01T09:00:00Z",
    updatedAt: new Date(Date.now() - 3 * 24 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "cfg-4",
    key: "api_rate_limit",
    description: "API requests per minute per user",
    valueType: "number",
    environments: [
      { environment: "development", value: 10000 },
      { environment: "staging", value: 1000 },
      { environment: "production", value: 1000 },
    ],
    createdBy: "Rahul Singh",
    updatedBy: "Rahul Singh",
    createdAt: "2024-01-20T14:00:00Z",
    updatedAt: new Date(Date.now() - 7 * 24 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "cfg-5",
    key: "maintenance_mode",
    description: "Toggle to show maintenance banner across app",
    valueType: "boolean",
    environments: [
      { environment: "development", value: false },
      { environment: "staging", value: false },
      { environment: "production", value: false },
    ],
    createdBy: "Nitin Kumar",
    updatedBy: "Nitin Kumar",
    createdAt: "2024-01-05T08:00:00Z",
    updatedAt: new Date(Date.now() - 14 * 24 * 60 * 60 * 1000).toISOString(),
  },
];

// ─── Audit Logs ───────────────────────────────────────────────────────────────

export const mockAuditLogs: AuditLog[] = [
  {
    id: "audit-1",
    action: "flag_enabled",
    actor: { id: "u1", name: "Nitin Kumar", email: "nitin@flagflow.io", avatar: undefined },
    target: { type: "flag", id: "flag-1", name: "new-checkout-flow" },
    environment: "production",
    changes: [{ field: "enabled", from: "false", to: "true" }],
    timestamp: new Date(Date.now() - 2 * 60 * 1000).toISOString(),
  },
  {
    id: "audit-2",
    action: "flag_updated",
    actor: { id: "u2", name: "Priya Sharma", email: "priya@flagflow.io" },
    target: { type: "flag", id: "flag-3", name: "dark-mode-beta" },
    environment: "production",
    changes: [{ field: "rolloutPercentage", from: "10", to: "25" }],
    timestamp: new Date(Date.now() - 35 * 60 * 1000).toISOString(),
  },
  {
    id: "audit-3",
    action: "config_updated",
    actor: { id: "u1", name: "Nitin Kumar", email: "nitin@flagflow.io" },
    target: { type: "config", id: "cfg-1", name: "max_upload_size_mb" },
    environment: "production",
    changes: [{ field: "value", from: "25", to: "50" }],
    timestamp: new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "audit-4",
    action: "flag_created",
    actor: { id: "u3", name: "Rahul Singh", email: "rahul@flagflow.io" },
    target: { type: "flag", id: "flag-6", name: "notification-center" },
    environment: undefined,
    changes: [],
    timestamp: new Date(Date.now() - 6 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "audit-5",
    action: "api_key_created",
    actor: { id: "u1", name: "Nitin Kumar", email: "nitin@flagflow.io" },
    target: { type: "api_key", id: "key-3", name: "Mobile App SDK Key" },
    environment: "production",
    changes: [],
    timestamp: new Date(Date.now() - 12 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "audit-6",
    action: "flag_disabled",
    actor: { id: "u2", name: "Priya Sharma", email: "priya@flagflow.io" },
    target: { type: "flag", id: "flag-2", name: "ai-search-v2" },
    environment: "staging",
    changes: [{ field: "enabled", from: "true", to: "false" }],
    timestamp: new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "audit-7",
    action: "member_invited",
    actor: { id: "u1", name: "Nitin Kumar", email: "nitin@flagflow.io" },
    target: { type: "member", id: "u4", name: "Ananya Reddy (ananya@flagflow.io)" },
    changes: [],
    timestamp: new Date(Date.now() - 2 * 24 * 60 * 60 * 1000).toISOString(),
  },
  {
    id: "audit-8",
    action: "config_created",
    actor: { id: "u3", name: "Rahul Singh", email: "rahul@flagflow.io" },
    target: { type: "config", id: "cfg-5", name: "maintenance_mode" },
    changes: [],
    timestamp: new Date(Date.now() - 3 * 24 * 60 * 60 * 1000).toISOString(),
  },
];

// ─── API Keys ─────────────────────────────────────────────────────────────────

export const mockApiKeys: ApiKey[] = [
  {
    id: "key-1",
    name: "Web App Client Key",
    key: "client_prod_a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6",
    environment: "production",
    type: "client",
    lastUsed: new Date(Date.now() - 5 * 60 * 1000).toISOString(),
    createdAt: "2024-01-01T00:00:00Z",
    createdBy: "Nitin Kumar",
  },
  {
    id: "key-2",
    name: "Backend Server Key",
    key: "server_prod_z9y8x7w6v5u4t3s2r1q0p9o8n7m6l5k4",
    environment: "production",
    type: "server",
    lastUsed: new Date(Date.now() - 2 * 60 * 1000).toISOString(),
    createdAt: "2024-01-01T00:00:00Z",
    createdBy: "Nitin Kumar",
  },
  {
    id: "key-3",
    name: "Mobile App SDK Key",
    key: "client_prod_j1k2l3m4n5o6p7q8r9s0t1u2v3w4x5y6",
    environment: "production",
    type: "client",
    lastUsed: new Date(Date.now() - 60 * 60 * 1000).toISOString(),
    createdAt: "2024-03-15T00:00:00Z",
    createdBy: "Nitin Kumar",
  },
  {
    id: "key-4",
    name: "Staging Integration",
    key: "server_stg_a2b3c4d5e6f7g8h9i0j1k2l3m4n5o6p7",
    environment: "staging",
    type: "server",
    lastUsed: new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString(),
    createdAt: "2024-02-01T00:00:00Z",
    createdBy: "Rahul Singh",
  },
  {
    id: "key-5",
    name: "Dev Environment",
    key: "client_dev_c3d4e5f6g7h8i9j0k1l2m3n4o5p6q7r8",
    environment: "development",
    type: "client",
    lastUsed: new Date(Date.now() - 10 * 60 * 1000).toISOString(),
    createdAt: "2024-01-01T00:00:00Z",
    createdBy: "Rahul Singh",
  },
];

// ─── SDK Connections ──────────────────────────────────────────────────────────

export const mockSdkConnections: SdkConnection[] = [
  { id: "sdk-1", language: "JavaScript", version: "2.4.1", environment: "production", lastSeen: new Date(Date.now() - 30 * 1000).toISOString(), status: "connected", requestsToday: 45_200 },
  { id: "sdk-2", language: "Python", version: "1.8.0", environment: "production", lastSeen: new Date(Date.now() - 2 * 60 * 1000).toISOString(), status: "connected", requestsToday: 12_800 },
  { id: "sdk-3", language: "Go", version: "1.2.3", environment: "staging", lastSeen: new Date(Date.now() - 15 * 60 * 1000).toISOString(), status: "connected", requestsToday: 3_400 },
  { id: "sdk-4", language: "Java", version: "3.1.0", environment: "production", lastSeen: new Date(Date.now() - 5 * 60 * 1000).toISOString(), status: "connected", requestsToday: 28_100 },
  { id: "sdk-5", language: "React Native", version: "2.2.0", environment: "production", lastSeen: new Date(Date.now() - 45 * 60 * 1000).toISOString(), status: "stale", requestsToday: 6_700 },
];

// ─── Analytics ────────────────────────────────────────────────────────────────

function generateSeries(days = 14): EvaluationDataPoint[] {
  const result: EvaluationDataPoint[] = [];
  for (let i = days - 1; i >= 0; i--) {
    const date = new Date(Date.now() - i * 24 * 60 * 60 * 1000);
    result.push({
      date: date.toISOString().split("T")[0],
      evaluations: Math.floor(Math.random() * 500_000) + 100_000,
      unique_users: Math.floor(Math.random() * 50_000) + 10_000,
    });
  }
  return result;
}

export const mockAnalytics: FlagAnalytics[] = mockFlags.map((flag) => ({
  flagId: flag.id,
  flagKey: flag.key,
  totalEvaluations: flag.evaluations,
  uniqueUsers: Math.floor(flag.evaluations * 0.6),
  enabledPercentage: flag.environments.find((e) => e.environment === "production")?.rolloutPercentage ?? 0,
  series: generateSeries(14),
}));

export const mockTotalSeries = generateSeries(30);
