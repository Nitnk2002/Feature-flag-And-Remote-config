"use client";
import { useState } from "react";
import { Copy, Check } from "lucide-react";
import { cn } from "@/lib/utils";
import { SyntaxHighlight } from "@/components/shared/SyntaxHighlight";

interface CodeSnippetProps {
  code: string;
  language?: string;
  className?: string;
  showLineNumbers?: boolean;
}

export function CodeSnippet({
  code,
  language,
  className,
  showLineNumbers = true,
}: CodeSnippetProps) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    await navigator.clipboard.writeText(code);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div
      className={cn("relative rounded-lg overflow-hidden border", className)}
      style={{ background: "var(--code-bg)", borderColor: "var(--code-border)" }}
    >
      {language && (
        <div
          className="flex items-center justify-between px-4 py-2 border-b"
          style={{ borderColor: "var(--code-border)", background: "var(--code-surface)" }}
        >
          <div className="flex items-center gap-2">
            <span className="w-2 h-2 rounded-full" style={{ background: "#38bdf8" }} />
            <span className="caption-mono" style={{ color: "var(--code-mute)" }}>
              {language}
            </span>
          </div>
          <button
            type="button"
            onClick={handleCopy}
            className="flex items-center gap-1.5 text-xs hover:text-white transition-colors cursor-pointer"
            style={{ color: copied ? "#34d399" : "var(--code-mute)" }}
          >
            {copied ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
            {copied ? "Copied" : "Copy"}
          </button>
        </div>
      )}
      {!language && (
        <button
          type="button"
          onClick={handleCopy}
          className="absolute top-3 right-3 flex items-center gap-1.5 text-xs hover:text-white transition-colors cursor-pointer z-10"
          style={{ color: copied ? "#34d399" : "var(--code-mute)" }}
        >
          {copied ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
          {copied ? "Copied" : "Copy"}
        </button>
      )}
      <pre
        className="p-4 text-[13px] overflow-x-auto leading-6"
        style={{ fontFamily: "var(--font-mono)", color: "var(--code-ink)" }}
      >
        <SyntaxHighlight code={code} language={language} showLineNumbers={showLineNumbers} />
      </pre>
    </div>
  );
}
