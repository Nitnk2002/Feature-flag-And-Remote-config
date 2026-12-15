// ─── Enums ──────────────────────────────────────────────────────────────────

export type Environment = "development" | "staging" | "production";
export type FlagType = "boolean" | "string" | "number" | "json";
export type FlagStatus = "enabled" | "disabled" | "partial" | "archived";
export type UserRole = "owner" | "admin" | "editor" | "viewer";
export type ConfigValueType = "string" | "boolean" | "number" | "json";
export type AuditAction =
  | "flag_created"
  | "flag_updated"
  | "flag_enabled"
  | "flag_disabled"
  | "flag_deleted"
  | "flag_archived"
  | "config_created"
  | "config_updated"
  | "config_deleted"
  | "api_key_created"
  | "api_key_revoked"
  | "member_invited"
  | "member_removed";

// ─── Core Entities ──────────────────────────────────────────────────────────

export interface User {
  id: string;
  name: string;
  email: string;
  avatar?: string;
  role: UserRole;
  createdAt: string;
}

export interface Organization {
  id: string;
  name: string;
  slug: string;
  plan: "hobby" | "pro" | "enterprise";
  memberCount: number;
  createdAt: string;
}

export interface Project {
  id: string;
  orgId: string;
  name: string;
  slug: string;
  description?: string;
  environments: Environment[];
  flagCount: number;
  configCount: number;
  createdAt: string;
}

// ─── Feature Flags ───────────────────────────────────────────────────────────

export interface TargetingRule {
  id: string;
  attribute: string;
  operator: "equals" | "not_equals" | "contains" | "in" | "not_in" | "gt" | "lt";
  value: string;
  serve: boolean | string | number;
}

export interface EnvironmentConfig {
  environment: Environment;
  enabled: boolean;
  rolloutPercentage: number;
  rules: TargetingRule[];
  targetedUserIds: string[];
}

export interface FeatureFlag {
  id: string;
  key: string;
  name: string;
  description: string;
  type: FlagType;
  status: FlagStatus;
  tags: string[];
  environments: EnvironmentConfig[];
  evaluations: number;
  createdBy: string;
  updatedBy: string;
  createdAt: string;
  updatedAt: string;
}

// ─── Remote Config ───────────────────────────────────────────────────────────

export interface RemoteConfig {
  id: string;
  key: string;
  description: string;
  valueType: ConfigValueType;
  environments: {
    environment: Environment;
    value: string | boolean | number | object;
  }[];
  createdBy: string;
  updatedBy: string;
  createdAt: string;
  updatedAt: string;
}

// ─── API Keys ────────────────────────────────────────────────────────────────

export interface ApiKey {
  id: string;
  name: string;
  key: string;
  environment: Environment;
  type: "client" | "server";
  lastUsed?: string;
  createdAt: string;
  createdBy: string;
}

// ─── Audit Logs ──────────────────────────────────────────────────────────────

export interface AuditLog {
  id: string;
  action: AuditAction;
  actor: {
    id: string;
    name: string;
    email: string;
    avatar?: string;
  };
  target: {
    type: "flag" | "config" | "api_key" | "member";
    id: string;
    name: string;
  };
  environment?: Environment;
  changes?: {
    field: string;
    from: string;
    to: string;
  }[];
  timestamp: string;
}

// ─── Analytics ───────────────────────────────────────────────────────────────

export interface EvaluationDataPoint {
  date: string;
  evaluations: number;
  unique_users: number;
}

export interface FlagAnalytics {
  flagId: string;
  flagKey: string;
  totalEvaluations: number;
  uniqueUsers: number;
  enabledPercentage: number;
  series: EvaluationDataPoint[];
}

// ─── SDK Health ──────────────────────────────────────────────────────────────

export interface SdkConnection {
  id: string;
  language: string;
  version: string;
  environment: Environment;
  lastSeen: string;
  status: "connected" | "stale" | "disconnected";
  requestsToday: number;
}

// ─── Stats ───────────────────────────────────────────────────────────────────

export interface DashboardStats {
  totalFlags: number;
  activeFlags: number;
  totalConfigs: number;
  evaluationsToday: number;
  connectedSdks: number;
  teamMembers: number;
}
