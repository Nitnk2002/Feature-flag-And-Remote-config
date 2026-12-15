# FlagFlow Official Lightweight Client SDKs

Zero-dependency client wrappers with local in-memory caching, `ETag` / `If-None-Match` conditional polling, single-round-trip bulk evaluation (`POST /api/client/flags/evaluate-all`), and real-time Server-Sent Events (`GET /api/client/stream`).

## TypeScript / JavaScript & React (`sdk/js/flagflow-client.ts`)

```ts
import { useState, useEffect } from "react";
import { FlagFlowClient, createUseFlagFlowHook } from "./sdk/js/flagflow-client";

const client = new FlagFlowClient({
  baseUrl: "http://localhost:8080",
  apiKey: "ff_prod_...",
  cacheTtlMs: 30_000,
});

// Single-round-trip bulk evaluation
const bundle = await client.evaluateAll({ userId: "user-42", attributes: { plan: "pro" } });

// React hook with real-time SSE auto-refresh
const useFlagFlow = createUseFlagFlowHook(useState, useEffect);
```

## Java 17+ (`sdk/java/FlagFlowSdkClient.java`)

```java
FlagFlowSdkClient client = new FlagFlowSdkClient("http://localhost:8080", "ff_prod_...");
boolean enabled = client.isEnabled("new-checkout", "user-42", Map.of("plan", "pro"), false);
String flagsJson = client.fetchFlagsWithEtag(); // sends If-None-Match automatically
```
