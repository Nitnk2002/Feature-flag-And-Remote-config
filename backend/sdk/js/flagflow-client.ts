/**
 * FlagFlow Lightweight TypeScript / JavaScript Client SDK
 * Features:
 *  - Zero runtime dependencies (uses native fetch + EventSource)
 *  - Bulk evaluation (POST /api/client/flags/evaluate-all) in a single round-trip
 *  - In-memory TTL caching + ETag / If-None-Match support for GET /api/client/flags & /configs
 *  - Real-time SSE streaming (GET /api/client/stream) with automatic cache invalidation
 */

export interface FlagEvaluationResult {
  flagKey: string;
  enabled: boolean;
  value: unknown;
  reason: string;
  environment: string;
}

export interface BulkEvaluationResult {
  environment: string;
  userId: string;
  evaluatedAt: string;
  flags: Record<string, FlagEvaluationResult>;
  configs: Record<string, unknown>;
}

export interface FlagFlowClientOptions {
  baseUrl: string;
  apiKey: string;
  cacheTtlMs?: number;
}

export interface UserContext {
  userId: string;
  attributes?: Record<string, unknown>;
}

export class FlagFlowClient {
  private readonly baseUrl: string;
  private readonly apiKey: string;
  private readonly cacheTtlMs: number;

  private bulkCache: { key: string; data: BulkEvaluationResult; expiresAt: number } | null = null;
  private flagsEtag: string | null = null;
  private flagsSnapshot: unknown[] = [];
  private listeners = new Set<() => void>();
  private sseAbortController: AbortController | null = null;

  constructor(options: FlagFlowClientOptions) {
    this.baseUrl = options.baseUrl.replace(/\/+$/, "");
    this.apiKey = options.apiKey;
    this.cacheTtlMs = options.cacheTtlMs ?? 30_000;
  }

  /**
   * Evaluates all flags and remote configs for a user context in one HTTP call.
   * Serves from in-memory cache while fresh.
   */
  async evaluateAll(context: UserContext, forceRefresh = false): Promise<BulkEvaluationResult> {
    const cacheKey = JSON.stringify(context);
    if (!forceRefresh && this.bulkCache && this.bulkCache.key === cacheKey && Date.now() < this.bulkCache.expiresAt) {
      return this.bulkCache.data;
    }

    const res = await fetch(`${this.baseUrl}/api/client/flags/evaluate-all`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-API-KEY": this.apiKey,
      },
      body: JSON.stringify({
        userId: context.userId,
        attributes: context.attributes ?? {},
      }),
    });

    if (!res.ok) {
      throw new Error(`FlagFlow evaluateAll failed: HTTP ${res.status}`);
    }

    const data = (await res.json()) as BulkEvaluationResult;
    this.bulkCache = {
      key: cacheKey,
      data,
      expiresAt: Date.now() + this.cacheTtlMs,
    };
    return data;
  }

  async isEnabled(flagKey: string, context: UserContext, fallback = false): Promise<boolean> {
    try {
      const bulk = await this.evaluateAll(context);
      return bulk.flags[flagKey]?.enabled ?? fallback;
    } catch {
      return fallback;
    }
  }

  async getConfig<T = unknown>(configKey: string, context: UserContext, fallback: T): Promise<T> {
    try {
      const bulk = await this.evaluateAll(context);
      const value = bulk.configs[configKey];
      return value !== undefined ? (value as T) : fallback;
    } catch {
      return fallback;
    }
  }

  /**
   * Conditional GET /api/client/flags using ETag / If-None-Match to avoid transferring unchanged payloads.
   */
  async fetchRawFlags(): Promise<unknown[]> {
    const headers: Record<string, string> = { "X-API-KEY": this.apiKey };
    if (this.flagsEtag) {
      headers["If-None-Match"] = this.flagsEtag;
    }

    const res = await fetch(`${this.baseUrl}/api/client/flags`, { headers });
    if (res.status === 304) {
      return this.flagsSnapshot;
    }
    if (!res.ok) {
      throw new Error(`FlagFlow fetchRawFlags failed: HTTP ${res.status}`);
    }
    const etag = res.headers.get("ETag");
    if (etag) this.flagsEtag = etag;
    this.flagsSnapshot = (await res.json()) as unknown[];
    return this.flagsSnapshot;
  }

  /**
   * Subscribes to Server-Sent Events (/api/client/stream) using fetch streaming so X-API-KEY header is sent securely.
   * Automatically invalidates local cache and notifies subscribers on any flag/config update.
   */
  startStreaming(onUpdate?: (event: { event: string; key?: string }) => void): () => void {
    this.stopStreaming();
    const controller = new AbortController();
    this.sseAbortController = controller;

    (async () => {
      try {
        const res = await fetch(`${this.baseUrl}/api/client/stream`, {
          headers: {
            Accept: "text/event-stream",
            "X-API-KEY": this.apiKey,
          },
          signal: controller.signal,
        });
        if (!res.ok || !res.body) return;

        const reader = res.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";

        while (!controller.signal.aborted) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          const frames = buffer.split("\n\n");
          buffer = frames.pop() ?? "";

          for (const frame of frames) {
            const dataLine = frame.split("\n").find((l) => l.startsWith("data:"));
            if (!dataLine) continue;
            try {
              const parsed = JSON.parse(dataLine.slice(5).trim());
              if (parsed.event && parsed.event !== "connected") {
                this.invalidateCache();
                onUpdate?.(parsed);
                this.listeners.forEach((fn) => fn());
              }
            } catch {
              // Ignore non-JSON heartbeat frames
            }
          }
        }
      } catch {
        // Stream aborted or disconnected
      }
    })();

    return () => this.stopStreaming();
  }

  stopStreaming(): void {
    if (this.sseAbortController) {
      this.sseAbortController.abort();
      this.sseAbortController = null;
    }
  }

  invalidateCache(): void {
    this.bulkCache = null;
    this.flagsEtag = null;
  }

  onChange(listener: () => void): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }
}

/**
 * Lightweight React hook wrapper (pass your React's useState & useEffect or import directly in a React app).
 */
export function createUseFlagFlowHook(
  useStateHook: <T>(initial: T) => [T, (next: T) => void],
  useEffectHook: (effect: () => void | (() => void), deps: unknown[]) => void
) {
  return function useFlagFlow(client: FlagFlowClient, context: UserContext, enableStream = true) {
    const [state, setState] = useStateHook<{
      loading: boolean;
      flags: Record<string, FlagEvaluationResult>;
      configs: Record<string, unknown>;
      error: string | null;
    }>({ loading: true, flags: {}, configs: {}, error: null });

    const contextKey = JSON.stringify(context);

    useEffectHook(() => {
      let active = true;
      const load = async (force = false) => {
        try {
          const res = await client.evaluateAll(context, force);
          if (active) {
            setState({ loading: false, flags: res.flags, configs: res.configs, error: null });
          }
        } catch (err) {
          if (active) {
            setState({
              loading: false,
              flags: {},
              configs: {},
              error: err instanceof Error ? err.message : "Failed to load flags",
            });
          }
        }
      };

      load(false);
      const unsubscribeChange = client.onChange(() => load(true));
      const stopStream = enableStream ? client.startStreaming() : undefined;

      return () => {
        active = false;
        unsubscribeChange();
        stopStream?.();
      };
    }, [client, contextKey, enableStream]);

    return {
      ...state,
      isEnabled: (key: string, fallback = false) => state.flags[key]?.enabled ?? fallback,
      getConfig: <T = unknown>(key: string, fallback: T): T =>
        state.configs[key] !== undefined ? (state.configs[key] as T) : fallback,
    };
  };
}
