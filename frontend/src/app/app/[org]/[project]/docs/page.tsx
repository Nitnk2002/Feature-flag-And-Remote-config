"use client";
import { motion } from "framer-motion";
import { BookOpen, Terminal, Monitor, Server } from "lucide-react";
import { getAuthUser } from "@/lib/api";
import { CodeSnippet } from "@/components/shared/CodeSnippet";

export default function DocsPage() {
  const authUser = getAuthUser();
  const projectId = authUser?.projectId || "default";

  return (
    <div className="max-w-4xl mx-auto space-y-8 pb-12">
      <div>
        <h1 className="text-2xl font-bold text-[var(--text)] flex items-center gap-2">
          <BookOpen className="w-6 h-6 text-[var(--accent)]" />
          Integration Guide
        </h1>
        <p className="text-[var(--muted)] mt-2">Learn how to connect your applications to FlagFlow.</p>
      </div>

      {/* API Keys */}
      <motion.section initial={{ opacity: 0, y: 20 }} animate={{ opacity: 1, y: 0 }} className="space-y-4">
        <h2 className="text-lg font-semibold text-[var(--text)]">1. Create an API Key</h2>
        <p className="text-sm text-[var(--muted)]">
          Before you can fetch flags or remote config, you must create an API key for your target environment on the <a href={`/app/${authUser?.orgSlug}/${authUser?.projectSlug}/api-keys`} className="text-[var(--accent)] hover:underline">API Keys page</a>.
        </p>
      </motion.section>

      {/* REST API */}
      <motion.section initial={{ opacity: 0, y: 20 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.1 }} className="space-y-4">
        <div className="flex items-center gap-2 text-lg font-semibold text-[var(--text)]">
          <Terminal className="w-5 h-5 text-[var(--green)]" />
          REST API Overview
        </div>
        <p className="text-sm text-[var(--muted)]">You can fetch all flags and configs for a project directly via REST.</p>
        <CodeSnippet
          language="bash"
          code={`curl -X GET "http://localhost:8080/api/projects/${projectId}/flags" \\
  -H "Authorization: Bearer YOUR_API_KEY" \\
  -H "Accept: application/json"`}
        />
      </motion.section>

      {/* Client-Side Integration */}
      <motion.section initial={{ opacity: 0, y: 20 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.2 }} className="space-y-4">
        <div className="flex items-center gap-2 text-lg font-semibold text-[var(--text)]">
          <Monitor className="w-5 h-5 text-[var(--blue)]" />
          Client-Side Integration (React)
        </div>
        <p className="text-sm text-[var(--muted)]">Use this pattern in your frontend applications to safely fetch user-specific feature flags.</p>
        <CodeSnippet
          language="typescript"
          code={`import { useEffect, useState } from 'react';

const FLAGFLOW_API = 'http://localhost:8080/api';
const PROJECT_ID = '${projectId}';
const CLIENT_KEY = 'your_client_side_api_key'; // Safe for browser

export function useFeatureFlags() {
  const [flags, setFlags] = useState({});

  useEffect(() => {
    async function fetchFlags() {
      const res = await fetch(\`\${FLAGFLOW_API}/projects/\${PROJECT_ID}/flags\`, {
        headers: { 'Authorization': \`Bearer \${CLIENT_KEY}\` }
      });
      const data = await res.json();
      
      // Map flag key to its value/status
      const flagMap = data.reduce((acc, flag) => {
        acc[flag.key] = flag.status === 'active';
        return acc;
      }, {});
      
      setFlags(flagMap);
    }
    
    fetchFlags();
  }, []);

  return flags;
}`}
        />
      </motion.section>

      {/* Server-Side Integration */}
      <motion.section initial={{ opacity: 0, y: 20 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.3 }} className="space-y-4">
        <div className="flex items-center gap-2 text-lg font-semibold text-[var(--text)]">
          <Server className="w-5 h-5 text-[var(--pink)]" />
          Server-Side Integration (Spring Boot)
        </div>
        <p className="text-sm text-[var(--muted)]">Fetch configurations securely in your backend services.</p>
        <CodeSnippet
          language="java"
          code={`import org.springframework.web.client.RestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;

public class FlagFlowClient {
    private static final String API_URL = "http://localhost:8080/api/projects/${projectId}";
    private static final String SERVER_KEY = "your_server_api_key";
    
    public FeatureFlag[] getFlags() {
        RestTemplate restTemplate = new RestTemplate();
        
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(SERVER_KEY);
        
        HttpEntity<String> entity = new HttpEntity<>(headers);
        
        return restTemplate.exchange(
            API_URL + "/flags",
            HttpMethod.GET,
            entity,
            FeatureFlag[].class
        ).getBody();
    }
}`}
        />
      </motion.section>
    </div>
  );
}
