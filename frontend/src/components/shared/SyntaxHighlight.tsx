"use client";

import React from "react";

interface SyntaxHighlightProps {
  code: string;
  language?: string;
  showLineNumbers?: boolean;
}

type TokenType =
  | "comment"
  | "string"
  | "keyword"
  | "boolean"
  | "number"
  | "function"
  | "jsonKey"
  | "flag"
  | "type"
  | "plain";

interface Token {
  type: TokenType;
  value: string;
}

const TOKEN_COLORS: Record<TokenType, string> = {
  comment: "#7c889b",
  string: "#34d399",   // emerald
  keyword: "#38bdf8",  // sky blue
  boolean: "#fbbf24",  // amber
  number: "#fb923c",   // warm orange
  function: "#22d3ee", // cyan
  jsonKey: "#60a5fa",  // developer blue
  flag: "#fb7185",     // crisp rose
  type: "#2dd4bf",     // teal
  plain: "#eef2f6",    // crisp off-white
};

const KEYWORDS = new Set([
  "import", "from", "export", "default", "const", "let", "var", "function",
  "async", "await", "return", "if", "else", "for", "while", "new", "try",
  "catch", "public", "private", "class", "static", "final", "void", "package",
  "def", "in", "as", "with", "func", "if", "curl", "POST", "GET", "PUT", "DELETE",
]);

const TYPES = new Set([
  "FlagFlow", "RestTemplate", "HttpHeaders", "HttpEntity", "HttpMethod",
  "FeatureFlag", "String", "FlagFlowClient", "Promise", "Response", "Map",
]);

const BOOLEANS = new Set(["true", "false", "null", "None", "True", "False", "undefined"]);

function tokenizeLine(line: string, lang: string): Token[] {
  const tokens: Token[] = [];
  let i = 0;

  // Whole-line or trailing comment check
  while (i < line.length) {
    // Comments: // or # (for python/bash)
    if (
      (line[i] === "/" && line[i + 1] === "/") ||
      (line[i] === "#" && (lang === "python" || lang === "bash" || lang === "sh"))
    ) {
      tokens.push({ type: "comment", value: line.slice(i) });
      break;
    }

    // Strings: '...', "...", `...`
    if (line[i] === '"' || line[i] === "'" || line[i] === "`") {
      const quote = line[i];
      let j = i + 1;
      while (j < line.length) {
        if (line[j] === "\\" && j + 1 < line.length) {
          j += 2;
          continue;
        }
        if (line[j] === quote) {
          j++;
          break;
        }
        j++;
      }
      const strVal = line.slice(i, j);
      // In JSON, a double-quoted string followed by ':' is a key
      const after = line.slice(j).trimStart();
      const isJsonKey = quote === '"' && after.startsWith(":");
      tokens.push({ type: isJsonKey ? "jsonKey" : "string", value: strVal });
      i = j;
      continue;
    }

    // CLI flags like -X, -H, --data
    if (
      (lang === "bash" || lang === "sh" || lang === "curl") &&
      line[i] === "-" &&
      (i === 0 || line[i - 1] === " ") &&
      i + 1 < line.length &&
      /[A-Za-z-]/.test(line[i + 1])
    ) {
      let j = i + 1;
      while (j < line.length && /[A-Za-z0-9_-]/.test(line[j])) j++;
      tokens.push({ type: "flag", value: line.slice(i, j) });
      i = j;
      continue;
    }

    // Numbers
    if (/[0-9]/.test(line[i]) && (i === 0 || !/[A-Za-z0-9_$]/.test(line[i - 1]))) {
      let j = i;
      while (j < line.length && /[0-9._]/.test(line[j])) j++;
      tokens.push({ type: "number", value: line.slice(i, j) });
      i = j;
      continue;
    }

    // Identifiers / keywords / functions
    if (/[A-Za-z_$]/.test(line[i])) {
      let j = i;
      while (j < line.length && /[A-Za-z0-9_$]/.test(line[j])) j++;
      const word = line.slice(i, j);
      const nextChar = line[j];
      if (KEYWORDS.has(word)) {
        tokens.push({ type: "keyword", value: word });
      } else if (BOOLEANS.has(word)) {
        tokens.push({ type: "boolean", value: word });
      } else if (TYPES.has(word)) {
        tokens.push({ type: "type", value: word });
      } else if (nextChar === "(") {
        tokens.push({ type: "function", value: word });
      } else {
        tokens.push({ type: "plain", value: word });
      }
      i = j;
      continue;
    }

    // Plain character(s)
    let j = i + 1;
    while (
      j < line.length &&
      !/[A-Za-z0-9_$"'`#/-]/.test(line[j])
    ) {
      j++;
    }
    tokens.push({ type: "plain", value: line.slice(i, j) });
    i = j;
  }

  return tokens;
}

export function SyntaxHighlight({
  code,
  language = "javascript",
  showLineNumbers = false,
}: SyntaxHighlightProps) {
  const normalizedLang = language.toLowerCase();
  const lines = code.split("\n");

  return (
    <code className="block font-mono">
      {lines.map((line, lineIdx) => {
        const tokens = tokenizeLine(line, normalizedLang);
        return (
          <div key={lineIdx} className="flex">
            {showLineNumbers && (
              <span
                className="select-none pr-4 text-right flex-shrink-0"
                style={{
                  color: "rgba(243, 244, 246, 0.25)",
                  minWidth: "2.25rem",
                  fontSize: "12px",
                }}
              >
                {lineIdx + 1}
              </span>
            )}
            <span className="flex-1 whitespace-pre">
              {tokens.length === 0
                ? " "
                : tokens.map((tok, idx) => (
                    <span key={idx} style={{ color: TOKEN_COLORS[tok.type] }}>
                      {tok.value}
                    </span>
                  ))}
            </span>
          </div>
        );
      })}
    </code>
  );
}
