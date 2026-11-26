"use client";

import { useState } from "react";
import { hasSourceDetail, sourceLabel, sourceLink } from "@/domain/product/facts";
import type { StoreFact } from "@/domain/product/store-types";

/** 사실의 출처 표시. 펼칠 것이 있으면 단추가 되어 원문 인용·근거·주소를 보여 준다. 사실 목록과 만들기가 같이 쓴다. */
export function FactSource({ fact }: { fact: StoreFact }) {
  const [open, setOpen] = useState(false);
  const label = sourceLabel(fact.source);
  const link = sourceLink(fact.source);
  if (!hasSourceDetail(fact)) return <p className="mt-1 text-xs text-muted">출처: {label}</p>;
  return (
    <div className="mt-1">
      <button type="button" aria-expanded={open} onClick={() => setOpen(!open)}
        className="-ml-1 inline-flex min-h-8 max-w-full items-center gap-1 rounded-md px-1 text-left text-xs font-semibold text-accent hover:text-accent-strong hover:underline">
        <span className="truncate">출처: {label}</span>
        <span aria-hidden="true">{open ? "▴" : "▾"}</span>
      </button>
      {open && (
        <div className="mt-1 space-y-1.5 border-l-2 border-line pl-3 text-sm">
          {fact.source.quote && <blockquote className="break-words text-ink">“{fact.source.quote}”</blockquote>}
          {fact.evidence && <p className="break-words text-muted">근거: {fact.evidence}</p>}
          {link && <a href={link} target="_blank" rel="noreferrer noopener" className="block truncate text-accent hover:underline">{link}</a>}
        </div>
      )}
    </div>
  );
}
